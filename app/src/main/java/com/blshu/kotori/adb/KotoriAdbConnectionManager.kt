package com.blshu.kotori.adb

import android.content.Context
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date

class KotoriAdbConnectionManager private constructor(
    private val context: Context
) : AbsAdbConnectionManager() {

    private val keyDir = File(context.filesDir, "adb_keys").apply { mkdirs() }
    private val privateKeyFile = File(keyDir, "kotori_key.pk8")
    private val certFile = File(keyDir, "kotori_cert.der")

    private val mPrivateKey: PrivateKey
    private val mCertificate: Certificate

    init {
        setHostAddress("127.0.0.1")

        if (privateKeyFile.exists() && certFile.exists()) {
            val keyBytes = privateKeyFile.readBytes()
            val kf = KeyFactory.getInstance("RSA")
            mPrivateKey = kf.generatePrivate(PKCS8EncodedKeySpec(keyBytes))

            val cf = CertificateFactory.getInstance("X.509")
            mCertificate = certFile.inputStream().use { cf.generateCertificate(it) }
        } else {
            val (priv, cert) = generateKeyAndCert()
            mPrivateKey = priv
            mCertificate = cert
            privateKeyFile.writeBytes(priv.encoded)
            certFile.writeBytes(cert.encoded)
        }
    }

    override fun getPrivateKey(): PrivateKey = mPrivateKey
    override fun getCertificate(): Certificate = mCertificate
    override fun getDeviceName(): String = "Kotori"

    private fun generateKeyAndCert(): Pair<PrivateKey, Certificate> {
        val kpg = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }
        val keyPair = kpg.generateKeyPair()

        val now = System.currentTimeMillis()
        val subject = X500Name("CN=Kotori")
        val serial = BigInteger.valueOf(now)
        val notBefore = Date(now - 24L * 60 * 60 * 1000)
        val notAfter = Date(now + 10L * 365 * 24 * 60 * 60 * 1000) // ~10년

        val certBuilder = JcaX509v3CertificateBuilder(
            subject,
            serial,
            notBefore,
            notAfter,
            subject,
            keyPair.public
        )
        val signer = JcaContentSignerBuilder("SHA256withRSA").build(keyPair.private)
        val cert = JcaX509CertificateConverter().getCertificate(certBuilder.build(signer))

        return keyPair.private to cert
    }

    companion object {
        @Volatile
        private var INSTANCE: KotoriAdbConnectionManager? = null

        fun getInstance(context: Context): KotoriAdbConnectionManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: KotoriAdbConnectionManager(context.applicationContext).also {
                    INSTANCE = it
                }
            }
        }
    }
}
