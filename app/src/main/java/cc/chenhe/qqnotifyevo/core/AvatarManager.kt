package cc.chenhe.qqnotifyevo.core

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.collection.LruCache
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URLEncoder
import kotlin.math.min

/**
 * 管理会话头像磁盘+内存二级缓存。
 *
 * 在某些情况，例如群聊消息或旧版 QQ 有多个联系人发来消息时，通知不会显示联系人头像。故缓存以作备用。
 *
 * 过期后依然可以成功读取缓存，下次请求保存头像时会覆盖。
 *
 * @param cacheDir 缓存文件夹。
 * @param period 缓存有效期（毫秒）。
 */
class AvatarManager private constructor(
    private val cacheDir: File,
    var period: Long
) {

    companion object {
        private const val TAG = "AvatarManager"
        private const val MAX_MEMORY_CACHE_SIZE = 5 * 1024 * 1024L

        @Volatile private var instance: AvatarManager? = null

        fun get(cacheDir: File, period: Long): AvatarManager {
            if (instance == null) {
                synchronized(AvatarManager::class) {
                    if (instance == null)
                        instance = AvatarManager(cacheDir, period)
                }
            }
            return requireNotNull(instance)
        }
    }

    private class AvatarLruCache : LruCache<String, Bitmap>(
        min((Runtime.getRuntime().freeMemory() / 4), MAX_MEMORY_CACHE_SIZE).toInt()
    ) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return value.allocationByteCount
        }
    }

    private val lru: AvatarLruCache = AvatarLruCache()

    init {
        if (!cacheDir.isDirectory) {
            cacheDir.mkdirs()
        }
    }

    fun saveAvatar(conversionId: String, bmp: Bitmap, force: Boolean = false): File {
        // 新通知携带的头像立即生效；刷新间隔只控制磁盘写入。
        lru.put(conversionId, bmp)
        val file = File(cacheDir, URLEncoder.encode(conversionId, "UTF-8"))
        if (force || !file.isFile || System.currentTimeMillis() - file.lastModified() > period) {
            try {
                FileOutputStream(file).use { outStream ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, outStream)
                }
            } catch (e: IOException) {
                Timber.tag(TAG).w(e, "Save avatar cache failed")
            }
        }
        return file
    }

    fun getAvatar(conversionId: String, legacyConversationName: String? = null): Bitmap? {
        lru[conversionId].also { if (it != null) return it }
        val file = File(cacheDir, URLEncoder.encode(conversionId, "UTF-8"))
        if (file.isFile) {
            val bitmap = try {
                val bitmap = BitmapFactory.decodeFile(file.absolutePath)
                if (bitmap != null) lru.put(conversionId, bitmap) else file.delete()
                bitmap
            } catch (e: Exception) {
                Timber.tag(TAG)
                    .e("Decode avatar file error, delete the cache. conversionId=$conversionId")
                e.printStackTrace()
                file.delete()
                lru.remove(conversionId)
                null
            }
            if (bitmap != null) return bitmap
        }
        // 旧版以名称的 hashCode 命名文件；只在迁移时读取旧文件，新缓存仍使用会话键。
        return legacyConversationName?.let { name ->
            getAvatar(name.hashCode().toString())?.also { saveAvatar(conversionId, it) }
        }
    }

    /**
     * 清空磁盘与内存缓存。
     */
    fun clearCache() {
        Timber.tag(TAG).d("Clear avatar cache in disk and memory.")
        cacheDir.listFiles()?.forEach { f ->
            f?.deleteRecursively()
        }
        lru.evictAll()
    }
}
