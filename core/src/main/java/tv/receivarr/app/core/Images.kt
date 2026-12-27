package tv.receivarr.app.core

import android.content.Context
import android.net.ConnectivityManager
import coil3.SingletonImageLoader
import coil3.decode.BlackholeDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import tv.receivarr.app.core.net.Http
import tv.receivarr.app.core.thumbnail.KeptPictures

/**
 * Images (logos, programme pictures) share the apps' HTTP client and one disk cache with no size
 * limit, kept with the app's files so Android doesn't empty it: what goes is what left the guide.
 */
fun appImageLoader(context: PlatformContext): ImageLoader =
    ImageLoader.Builder(context)
        .components { add(OkHttpNetworkFetcherFactory(callFactory = { Http.client })) }
        .diskCache {
                DiskCache.Builder()
                    .directory(context.filesDir.resolve("images"))
                    .maxSizeBytes(Long.MAX_VALUE)
                    .build()
            }
        .crossfade(true)
        .build()

/** Downloads the channel logos into the disk cache, a few at a time; one that fails is skipped. */
suspend fun preloadImages(
    context: Context, urls: List<String>, disk: CachePolicy = CachePolicy.ENABLED,
    onProgress: (Float) -> Unit = {},
) = coroutineScope {
    val loader = SingletonImageLoader.get(context)
    val slots = Semaphore(8)
    val wanted = urls.filter { it.isNotBlank() }.distinct()
    var done = 0
    wanted.forEach { url ->
        launch {
            slots.withPermit {
                loader.execute(ImageRequest.Builder(context).data(url).size(256).memoryCachePolicy(CachePolicy.DISABLED).diskCachePolicy(disk).build())
                onProgress(++done / wanted.size.toFloat())
            }
        }
    }
}

/**
 * Saves every programme picture of the guide, two at a time behind whatever is on screen, and drops
 * the ones whose programmes have left it. On a metered connection (mobile data) they are left to be
 * fetched as they come on screen.
 */
suspend fun cacheProgrammeImages(context: Context, urls: Set<String>) = withContext(Dispatchers.IO) {
    if (urls.isEmpty()) return@withContext
    val loader = SingletonImageLoader.get(context)
    val disk = loader.diskCache ?: return@withContext
    // Where the pictures were before: Android's cache folder.
    context.cacheDir.resolve("images").deleteRecursively()
    val list = context.filesDir.resolve("programme-images.txt")
    if (list.exists()) list.readLines().filterNot { it in urls }.forEach { disk.remove(it) }
    list.writeText(urls.joinToString("\n"))
    if (context.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered == true) return@withContext
    val slots = Semaphore(2)
    coroutineScope {
        for (url in urls) {
            if (disk.openSnapshot(url)?.also { it.close() } != null) continue
            val address = KeptPictures.address(url) ?: continue
            slots.acquire()
            launch {
                try {
                    // Saved only: decoding each one would cost the box for nothing.
                    loader.execute(
                        ImageRequest.Builder(context).data(address).diskCacheKey(url).decoderFactory(BlackholeDecoder.Factory())
                            .memoryCachePolicy(CachePolicy.DISABLED).build(),
                    )
                } finally {
                    slots.release()
                }
            }
        }
    }
}

/**
 * Fetches the logos again over the saved copies, in case one changed on the server (same address).
 * A logo that can't be fetched keeps the one there was.
 */
suspend fun refetchImages(context: Context, urls: List<String>) = preloadImages(context, urls, CachePolicy.WRITE_ONLY)

/** Forgets the pictures held in memory, so the screens read the saved copies again. */
fun clearImages(context: Context) {
    val loader = SingletonImageLoader.get(context)
    loader.memoryCache?.clear()
}
