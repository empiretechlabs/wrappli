package net.wzmn.wrappli.apkengine

import org.bouncycastle.cert.jcajce.JcaCertStore
import org.bouncycastle.cms.CMSProcessableByteArray
import org.bouncycastle.cms.CMSSignedDataGenerator
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.Base64
import java.util.jar.Attributes
import java.util.jar.Manifest
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Turns an unsigned APK (from [ApkEngine.writeUnsigned]) into a signed Android App Bundle (.aab)
 * for download: the same app, for stores that take a bundle (Google Play and others).
 *
 * Layout follows bundletool's single-module base: entries under `base/`, plus [BUNDLE_CONFIG].
 * Signed with JAR v1 (required for AABs).
 */
object AabEngine {
    private const val BUNDLE_CONFIG = "BundleConfig.pb"
    private const val MF = "META-INF/MANIFEST.MF"
    private const val SF = "META-INF/WRAPPLI.SF"
    private const val RSA = "META-INF/WRAPPLI.RSA"

    /**
     * Minimal [BUNDLE_CONFIG] (bundletool 1.18.1, ABI/density/language splits, common
     * uncompressed globs). Built to match [com.android.bundle.Config.BundleConfig].
     */
    private val BUNDLE_CONFIG_BYTES = Base64.getDecoder().decode(
        "CggKBjEuMTguMSIOCgwKAggBCgIIAgoCCAMq/QMKCSoqLjNbZ0ddMgoMKiouM1tn" +
            "R11bcFBdChAqKi4zW2dHXVtwUF1bcFBdChEqKi4zW2dHXVtwUF1bcFBdMgoPKiou" +
            "W2FBXVthQV1bY0NdCg8qKi5bYUFdW21NXVtyUl0KDyoqLlthQV1bd1ddW2JCXQoP" +
            "KiouW2dHXVtpSV1bZkZdCg8qKi5baUldW21NXVt5WV0KDyoqLltqSl1bZUVdW3RU" +
            "XQoTKiouW2pKXVtwUF1bZUVdW2dHXQoPKiouW2pKXVtwUF1bZ0ddCg8qKi5bbU1d" +
            "W2lJXVtkRF0KEyoqLlttTV1baUldW2REXVtpSV0KDyoqLlttTV1ba0tdW3ZWXQoM" +
            "KiouW21NXVtwUF0zCgwqKi5bbU1dW3BQXTQKEyoqLlttTV1bcFBdW2VFXVtnR10K" +
            "DyoqLlttTV1bcFBdW2dHXQoPKiouW29PXVtnR11bZ0ddChMqKi5bb09dW3BQXVt1" +
            "VV1bc1NdCg8qKi5bcFBdW25OXVtnR10KEyoqLltyUl1bdFRdW3RUXVt0VF0KDyoq" +
            "Llt3V11bYUFdW3ZWXQoTKiouW3dXXVtlRV1bYkJdW21NXQoTKiouW3dXXVtlRV1b" +
            "YkJdW3BQXQoPKiouW3dXXVttTV1bYUFdCg8qKi5bd1ddW21NXVt2Vl0KDyoqLlt4" +
            "WF1bbU1dW2ZGXQ==",
    )

    fun build(unsignedApk: File, key: SigningKey, out: File) {
        val unsignedAab = File(out.parentFile, out.name + ".unsigned")
        try {
            writeUnsigned(unsignedApk, unsignedAab)
            signJar(unsignedAab, key, out)
        } finally {
            unsignedAab.delete()
        }
    }

    /** APK zip → AAB zip (unsigned): move entries under `base/`, add [BUNDLE_CONFIG]. */
    fun writeUnsigned(apk: File, out: File) {
        val entries = LinkedHashMap<String, ByteArray>()
        ZipFile(apk).use { zip ->
            for (e in zip.entries().asSequence().sortedBy { it.name }) {
                if (e.isDirectory || isSignatureFile(e.name)) continue
                val data = zip.getInputStream(e).readBytes()
                val name = when {
                    e.name == "AndroidManifest.xml" -> "base/manifest/AndroidManifest.xml"
                    e.name.matches(Regex("classes\\d*\\.dex")) -> "base/dex/${e.name}"
                    e.name.startsWith("lib/") -> "base/${e.name}"
                    e.name.startsWith("assets/") -> "base/${e.name}"
                    e.name.startsWith("res/") -> "base/${e.name}"
                    e.name == "resources.arsc" -> "base/resources.pb"
                    else -> "base/root/${e.name}"
                }
                entries[name] = data
            }
        }
        entries[BUNDLE_CONFIG] = BUNDLE_CONFIG_BYTES
        out.outputStream().buffered().use { os ->
            ZipOutputStream(os).use { zos ->
                zos.setLevel(Deflater.DEFAULT_COMPRESSION)
                for ((name, data) in entries.toSortedMap()) {
                    val entry = ZipEntry(name)
                    zos.putNextEntry(entry)
                    zos.write(data)
                    zos.closeEntry()
                }
            }
        }
    }

    /** JAR v1 signature (MANIFEST.MF + .SF + .RSA), as Google Play expects for AABs. */
    fun signJar(input: File, key: SigningKey, out: File) {
        val files = LinkedHashMap<String, ByteArray>()
        ZipFile(input).use { zip ->
            for (e in zip.entries().asSequence()) {
                if (e.isDirectory || isSignatureFile(e.name)) continue
                files[e.name] = zip.getInputStream(e).readBytes()
            }
        }
        val digester = MessageDigest.getInstance("SHA-256")
        val manifest = Manifest()
        manifest.mainAttributes[Attributes.Name.MANIFEST_VERSION] = "1.0"
        manifest.mainAttributes[Attributes.Name("Created-By")] = "Wrappli"
        for ((name, data) in files.toSortedMap()) {
            val attr = Attributes()
            attr[Attributes.Name("SHA-256-Digest")] = Base64.getEncoder().encodeToString(digester.digest(data))
            digester.reset()
            manifest.entries[name] = attr
        }
        val mfBytes = ByteArrayOutputStream().also { manifest.write(it) }.toByteArray()

        val sf = Manifest()
        sf.mainAttributes[Attributes.Name.SIGNATURE_VERSION] = "1.0"
        sf.mainAttributes[Attributes.Name("Created-By")] = "Wrappli"
        sf.mainAttributes[Attributes.Name("SHA-256-Digest-Manifest")] =
            Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(mfBytes))
        // Per-entry digests of the manifest sections (same order as written).
        val mfText = mfBytes.toString(Charsets.UTF_8)
        for (name in files.keys.sorted()) {
            val section = manifestSection(mfText, name) ?: continue
            val attr = Attributes()
            attr[Attributes.Name("SHA-256-Digest")] =
                Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(section.toByteArray(Charsets.UTF_8)))
            sf.entries[name] = attr
        }
        val sfBytes = ByteArrayOutputStream().also { sf.write(it) }.toByteArray()
        val rsaBytes = pkcs7Sign(sfBytes, key)

        out.outputStream().buffered().use { os ->
            ZipOutputStream(os).use { zos ->
                fun put(name: String, data: ByteArray, stored: Boolean = false) {
                    val entry = ZipEntry(name)
                    if (stored) {
                        entry.method = ZipEntry.STORED
                        entry.size = data.size.toLong()
                        entry.compressedSize = data.size.toLong()
                        val crc = CRC32().also { it.update(data) }
                        entry.crc = crc.value
                    }
                    zos.putNextEntry(entry)
                    zos.write(data)
                    zos.closeEntry()
                }
                for ((name, data) in files.toSortedMap()) put(name, data)
                put(MF, mfBytes)
                put(SF, sfBytes)
                put(RSA, rsaBytes)
            }
        }
    }

    private fun manifestSection(mfText: String, name: String): String? {
        val header = "Name: $name\r\n"
        val i = mfText.indexOf(header)
        if (i < 0) {
            val headerN = "Name: $name\n"
            val j = mfText.indexOf(headerN)
            if (j < 0) return null
            val end = mfText.indexOf("\n\n", j).let { if (it < 0) mfText.length else it + 2 }
            return mfText.substring(j, end).replace("\n", "\r\n").let { if (it.endsWith("\r\n\r\n")) it else "$it\r\n" }
        }
        val end = mfText.indexOf("\r\n\r\n", i).let { if (it < 0) mfText.length else it + 4 }
        return mfText.substring(i, end)
    }

    private fun pkcs7Sign(data: ByteArray, key: SigningKey): ByteArray {
        val signer = JcaContentSignerBuilder(
            when (key.privateKey.algorithm) {
                "EC", "ECDSA" -> "SHA256withECDSA"
                else -> "SHA256withRSA"
            },
        ).build(key.privateKey)
        val gen = CMSSignedDataGenerator()
        gen.addSignerInfoGenerator(
            JcaSignerInfoGeneratorBuilder(JcaDigestCalculatorProviderBuilder().build())
                .build(signer, key.certificate),
        )
        gen.addCertificates(JcaCertStore(listOf(key.certificate)))
        return gen.generate(CMSProcessableByteArray(data), false).encoded
    }

    private fun isSignatureFile(name: String): Boolean {
        if (!name.startsWith("META-INF/")) return false
        val base = name.removePrefix("META-INF/")
        if (base.contains('/')) return false
        return base == "MANIFEST.MF" || base.endsWith(".SF") || base.endsWith(".RSA") ||
            base.endsWith(".DSA") || base.endsWith(".EC") || base.startsWith("SIG-")
    }
}
