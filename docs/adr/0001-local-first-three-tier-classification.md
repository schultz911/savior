# Three-tier SMS classification with opt-in OpenRouter parsing

Savio₹ gates all incoming and batch SMS messages locally first to drop OTPs, personal messages, and loan-disbursal spam. When the user has opted in by configuring an OpenRouter API key, candidate financial SMS messages are parsed and validated by OpenRouter first (with on-device AICore and deterministic local regex as fallbacks). Without an API key, classification stays 100% on-device (AICore, then local regex and user rules).

<!-- AUTO-GENERATED: current-boundary -->
> **Current behavior** · [previewManualSms](../../app/src/main/java/com/example/ui/ExpenseViewModel.kt)
>
> Review screens sensitive text, payment status and amounts locally. A locally recognized refund returns immediately. With a configured key, Review can send the remaining text to OpenRouter. Review keeps a local expense match if the response is missing, the label is unknown, the amount fails validation or the model calls the debit a refund. Exchange rates use a separate request.
<!-- END AUTO-GENERATED: current-boundary -->

## Considered Options

- **Regex-first even when OpenRouter is configured**: Saves API calls on known merchants, rejected because regex alone lets promotional loan-disbursal spam slip through and extracts noisy merchant strings on unfamiliar Indian bank templates when the user explicitly supplied an OpenRouter key for higher accuracy.
- **Unfiltered cloud parsing**: Sends every incoming SMS to OpenRouter, rejected because OTPs, 2FA codes, and private texts must never leave the device.

## Consequences

- OTPs, personal texts, and promotional loan spam are filtered locally before any AI call.
- Users who configure an OpenRouter API key get LLM-grade spam rejection and merchant extraction on every candidate financial SMS, while user `MerchantRule` overrides still take precedence during insertion.
- Any AI-extracted amount must match a numeric token present in the raw SMS, and AI-classified refunds require local refund corroboration before offsetting an existing transaction.
