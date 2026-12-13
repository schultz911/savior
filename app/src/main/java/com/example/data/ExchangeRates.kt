package com.example.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.IOException
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import java.util.concurrent.TimeUnit

internal class ExchangeRates(private val context: Context) {
    private val cache = context.getSharedPreferences("reference_exchange_rates", Context.MODE_PRIVATE)
    private val refreshMutex = Mutex()
    private val client = OkHttpClient.Builder().callTimeout(4, TimeUnit.SECONDS).build()

    fun withCachedRate(expense: ExpenseEntity, displayCurrency: String): ExpenseEntity {
        val from = code(expense.sourceCurrency ?: expense.currency)
        val to = code(displayCurrency)
        val rate = if (from == to) 1.0 else cachedRate(key(expense.timestamp, from, to))
        return project(expense, displayCurrency, rate)
    }

    suspend fun refresh(dao: ExpenseDao, preferences: ExpensePreferences) = withContext(Dispatchers.IO) {
        refreshMutex.withLock {
            val target = preferences.currency
            val quote = code(target)
            val attempts = mutableMapOf<String, Double?>()
            val convertedPending = mutableListOf<ExpenseEntity>()
            var transientFailures = 0
            for (expense in dao.getExpensesNeedingConversion(target)) {
                if (preferences.currency != target) break
                // Older builds stored the parsed number under the display label.
                val original = withLegacySource(expense)
                val base = code(original.sourceCurrency ?: original.currency)
                val cacheKey = key(expense.timestamp, base, quote)
                val rate = if (base == quote) 1.0 else {
                    cachedRate(cacheKey) ?: if (attempts.containsKey(cacheKey)) {
                        attempts[cacheKey]
                    } else {
                        val date = cacheKey.substringBefore('/')
                        val fetched = if (transientFailures >= 2) null else try {
                            fetch(base, quote, date).also { transientFailures = 0 }
                        } catch (_: IOException) {
                            transientFailures++
                            null
                        }
                        fetched.also { attempts[cacheKey] = it }
                    }
                }
                val converted = project(original, target, rate)
                if (converted != expense && preferences.currency == target) {
                    try {
                        val latest = dao.getExpenseById(expense.id) ?: continue
                        val latestOriginal = withLegacySource(latest)
                        if (latest.timestamp != expense.timestamp ||
                            code(latestOriginal.sourceCurrency ?: latestOriginal.currency) != base) continue
                        val updated = project(latestOriginal, target, rate)
                        if (dao.updateConversion(
                                latest.id, latest.currency, latest.amount, latest.refundedAmount,
                                latest.sourceAmount, latest.sourceCurrency, latest.sourceRefundedAmount,
                                target, updated.amount, updated.refundedAmount,
                                checkNotNull(updated.sourceAmount), checkNotNull(updated.sourceCurrency),
                                checkNotNull(updated.sourceRefundedAmount)
                            ) > 0 && latest.isConversionPending && updated.hasDisplayAmount(target)) {
                            convertedPending += updated
                        }
                    } catch (_: android.database.sqlite.SQLiteConstraintException) {
                        // Skip colliding pending row rather than aborting remaining conversions
                    }
                }
            }
            if (convertedPending.isNotEmpty() && preferences.currency == target) {
                com.example.service.ExpenseProcessingHelper.checkCategoryLimitAlerts(context, convertedPending)
            }
        }
    }

    suspend fun currentRate(from: String, to: String): Double? = withContext(Dispatchers.IO) {
        val base = code(from)
        val quote = code(to)
        if (base == quote) return@withContext 1.0
        val date = com.example.util.Formatters.formatIsoDate(System.currentTimeMillis())
        cachedRate("$date/$base/$quote") ?: try {
            fetch(base, quote, date)
        } catch (_: IOException) {
            null
        }
    }

    private fun fetch(base: String, quote: String, date: String): Double? {
        if (base.length != 3 || quote.length != 3) return null
        val request = Request.Builder()
            .url("https://api.frankfurter.dev/v2/rates?base=$base&quotes=$quote&date=$date")
            .build()
        return try {
            client.newCall(request).execute().use { response ->
                if (response.code in 500..599 || response.code == 429) throw IOException("Rate service unavailable")
                if (!response.isSuccessful) return null
                val json = JSONArray(response.body?.string() ?: return null).optJSONObject(0) ?: return null
                if (json.optString("base") != base || json.optString("quote") != quote) return null
                json.optDouble("rate").takeIf { it.isFinite() && it > 0.0 }?.also { rate ->
                    cache.edit().putLong("$date/$base/$quote", rate.toBits()).apply()
                }
            }
        } catch (_: org.json.JSONException) {
            null
        }
    }

    private fun cachedRate(key: String): Double? =
        Double.fromBits(cache.getLong(key, 0L)).takeIf { it.isFinite() && it > 0.0 }

    private fun key(timestamp: Long, base: String, quote: String): String {
        val day = com.example.util.Formatters.formatIsoDate(timestamp)
        return "$day/$base/$quote"
    }

    companion object {
        fun code(label: String): String = when (label.trim()) {
            "₹", "Rs", "Rs." -> "INR"
            "$", "US$" -> "USD"
            "€" -> "EUR"
            "£" -> "GBP"
            "CA$" -> "CAD"
            "AU$" -> "AUD"
            "¥" -> "JPY"
            else -> label.trim().uppercase(Locale.US).takeIf {
                it.length == 3 && it.all { letter -> letter in 'A'..'Z' }
            }.orEmpty()
        }

        fun withLegacySource(expense: ExpenseEntity): ExpenseEntity {
            if (expense.sourceCurrency != null || expense.smsId <= 0) return expense
            val parsed = com.example.sms.SmsParser.parse(expense.rawBody, expense.sender) ?: return expense
            val source = code(parsed.currency)
            return if (kotlin.math.abs(parsed.amount - expense.amount) < 0.00000001 &&
                source.isNotEmpty() && source != code(expense.currency)
            ) expense.copy(sourceCurrency = parsed.currency) else expense
        }

        fun project(expense: ExpenseEntity, displayCurrency: String, rate: Double?): ExpenseEntity {
            val sourceAmount = expense.sourceAmount ?: expense.amount
            val sourceCurrency = expense.sourceCurrency ?: expense.currency
            val sourceRefund = expense.sourceRefundedAmount ?: expense.refundedAmount
            fun convert(amount: Double): Double {
                if (rate == null || !rate.isFinite() || rate <= 0.0) return 0.0
                return BigDecimal.valueOf(amount).multiply(BigDecimal.valueOf(rate))
                    .setScale(8, RoundingMode.HALF_UP).toDouble()
            }
            return expense.copy(
                amount = convert(sourceAmount),
                currency = displayCurrency,
                refundedAmount = convert(sourceRefund),
                sourceAmount = sourceAmount,
                sourceCurrency = sourceCurrency,
                sourceRefundedAmount = sourceRefund
            )
        }
    }
}
