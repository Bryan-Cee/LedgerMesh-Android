package com.example.arthone.di

import android.content.Context
import androidx.room.Room
import com.example.arthone.data.db.ArthOneDatabase
import com.example.arthone.data.db.dao.AggregateDao
import com.example.arthone.data.db.dao.CategoryDao
import com.example.arthone.data.db.dao.ImportSessionDao
import com.example.arthone.data.db.dao.ObservationDao
import com.example.arthone.data.db.dao.OpsLogDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Singleton

/**
 * Hilt module that provides the SQLCipher-encrypted Room database and all DAOs
 * as singleton-scoped dependencies.
 */
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): ArthOneDatabase {
        val passphrase = getOrCreateDatabasePassphrase(context)
        val factory = SupportOpenHelperFactory(passphrase)

        return Room.databaseBuilder(
            context,
            ArthOneDatabase::class.java,
            "arthone.db"
        )
            .openHelperFactory(factory)
            .addMigrations(
                ArthOneDatabase.MIGRATION_1_2,
                ArthOneDatabase.MIGRATION_2_3,
                ArthOneDatabase.MIGRATION_3_4
            )
            .build()
    }

    private fun getOrCreateDatabasePassphrase(context: Context): ByteArray {
        val prefs = context.getSharedPreferences(DB_KEY_PREFS, Context.MODE_PRIVATE)
        val encoded = prefs.getString(DB_KEY_BLOB, null)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")

        if (encoded != null) {
            val blob = Base64.decode(encoded, Base64.NO_WRAP)
            val ivLength = blob[0].toInt() and 0xff
            val iv = blob.copyOfRange(1, 1 + ivLength)
            val encrypted = blob.copyOfRange(1 + ivLength, blob.size)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateMasterKey(), GCMParameterSpec(128, iv))
            return cipher.doFinal(encrypted)
        }

        val passphrase = ByteArray(32).also(SecureRandom()::nextBytes)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateMasterKey())
        val iv = checkNotNull(cipher.iv) { "Android Keystore did not generate an IV" }
        val encrypted = cipher.doFinal(passphrase)
        val blob = byteArrayOf(iv.size.toByte()) + iv + encrypted
        prefs.edit().putString(DB_KEY_BLOB, Base64.encodeToString(blob, Base64.NO_WRAP)).apply()
        return passphrase
    }

    private fun getOrCreateMasterKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = keyStore.getEntry(MASTER_KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val generator = KeyGenerator.getInstance("AES", "AndroidKeyStore")
        val spec = android.security.keystore.KeyGenParameterSpec.Builder(
            MASTER_KEY_ALIAS,
            android.security.keystore.KeyProperties.PURPOSE_ENCRYPT or
                android.security.keystore.KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private const val DB_KEY_PREFS = "arthone_db_key"
    private const val DB_KEY_BLOB = "passphrase_blob"
    private const val MASTER_KEY_ALIAS = "arthone_db_master"

    @Provides
    fun provideObservationDao(db: ArthOneDatabase): ObservationDao = db.observationDao()

    @Provides
    fun provideAggregateDao(db: ArthOneDatabase): AggregateDao = db.aggregateDao()

    @Provides
    fun provideImportSessionDao(db: ArthOneDatabase): ImportSessionDao =
        db.importSessionDao()

    @Provides
    fun provideOpsLogDao(db: ArthOneDatabase): OpsLogDao = db.opsLogDao()

    @Provides
    fun provideCategoryDao(db: ArthOneDatabase): CategoryDao = db.categoryDao()
}
