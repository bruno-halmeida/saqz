package br.com.saqz.groups.presentation.photo

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.ImageLoader
import coil3.compose.LocalPlatformContext
import coil3.compose.SubcomposeAsyncImage
import coil3.request.ImageRequest
import org.koin.mp.KoinPlatformTools

internal fun groupPhotoUrl(groupId: String, version: Long): String = "/api/groups/$groupId/photo?v=$version"

/** A faixa panorâmica enquadra o terço superior da foto da turma, onde costumam ficar os rostos. */
internal val GroupCoverAlignment: Alignment = BiasAlignment(0f, -0.324f)

@Composable
internal fun GroupRemotePhotoRoot(
    photoUrl: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    fallback: @Composable () -> Unit,
) {
    val loader = remember { KoinPlatformTools.defaultContext().getOrNull()?.getOrNull<ImageLoader>() }
    GroupRemotePhoto(photoUrl, loader, modifier, contentScale, alignment, fallback)
}

@Composable
internal fun GroupRemotePhoto(
    photoUrl: String?,
    loader: ImageLoader?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    fallback: @Composable () -> Unit,
) {
    val currentFallback by rememberUpdatedState(fallback)
    val fallbackContent = remember { movableContentOf { currentFallback() } }
    val remoteUrl = photoUrl?.takeUnless { it.startsWith("pending:") }
    val context = LocalPlatformContext.current
    val request = if (loader != null && remoteUrl != null) {
        remember(context, remoteUrl) {
            ImageRequest.Builder(context)
                .data(remoteUrl)
                .memoryCacheKey(remoteUrl)
                .diskCacheKey(remoteUrl)
                .build()
        }
    } else {
        null
    }
    if (request == null || loader == null) {
        fallbackContent()
        return
    }
    SubcomposeAsyncImage(
        model = request,
        imageLoader = loader,
        contentDescription = null,
        modifier = modifier,
        contentScale = contentScale,
        alignment = alignment,
        loading = { fallbackContent() },
        error = { fallbackContent() },
    )
}
