package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Two portable IDs confirmed to represent one imported SMS, retained across deletions. */
@Entity(tableName = "vault_aliases")
data class VaultAlias(@PrimaryKey val remoteId: String, val localId: String)
