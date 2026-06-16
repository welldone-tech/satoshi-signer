package com.remotesigner.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

class InboxStatusConverter {
    @TypeConverter
    fun fromStatus(status: InboxStatus): String = status.name

    @TypeConverter
    fun toStatus(value: String): InboxStatus = try {
        InboxStatus.valueOf(value)
    } catch (_: IllegalArgumentException) {
        InboxStatus.PENDING
    }
}

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS inbox_items (
                id TEXT NOT NULL PRIMARY KEY,
                psbtBytes BLOB NOT NULL,
                label TEXT NOT NULL,
                amount TEXT NOT NULL,
                senderNpub TEXT NOT NULL,
                receivedAt INTEGER NOT NULL,
                status TEXT NOT NULL,
                rawHex TEXT,
                txid TEXT,
                network TEXT NOT NULL
            )
        """.trimIndent())
    }
}

// Inbox amounts are now stored as satoshis (Long) instead of a pre-formatted BTC
// string, so the UI formats them at render (dot separator, future denomination
// switching). Existing rows carry the old `amount` TEXT column and aren't worth
// backfilling — drop & recreate the table (approved on SIG-15; anything still
// pending re-arrives from the relay). The DDL must match Room's expected v3
// schema for `inbox_items` exactly.
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("DROP TABLE IF EXISTS inbox_items")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `inbox_items` (" +
                "`id` TEXT NOT NULL, `psbtBytes` BLOB NOT NULL, `label` TEXT NOT NULL, " +
                "`amountSats` INTEGER, `senderNpub` TEXT NOT NULL, `receivedAt` INTEGER NOT NULL, " +
                "`status` TEXT NOT NULL, `rawHex` TEXT, `txid` TEXT, `network` TEXT NOT NULL, " +
                "PRIMARY KEY(`id`))",
        )
    }
}

@Database(
    entities = [Contact::class, ContactFingerprint::class, InboxItemEntity::class],
    version = 3,
)
@TypeConverters(InboxStatusConverter::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun contactDao(): ContactDao
    abstract fun inboxDao(): InboxDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "satoshi-signer.db",
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build().also { INSTANCE = it }
            }
    }
}
