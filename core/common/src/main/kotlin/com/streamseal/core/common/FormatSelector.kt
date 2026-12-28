package com.streamseal.core.common

import com.streamseal.core.model.AudioFormat
import com.streamseal.core.model.DownloadMode
import com.streamseal.core.model.DownloadRequest
import com.streamseal.core.model.QualityPreference
import com.streamseal.core.model.VideoContainer

object FormatSelector {

    fun buildFormatExpression(request: DownloadRequest): String {
        return when (request.mode) {
            DownloadMode.AUDIO -> {
                if (!request.formatId.isNullOrBlank()) {
                    request.formatId!!
                } else {
                    when (request.audioFormat) {
                        AudioFormat.M4A, AudioFormat.AAC -> "bestaudio[ext=m4a]/bestaudio/best"
                        AudioFormat.OPUS -> "bestaudio[acodec=opus]/bestaudio/best"
                        AudioFormat.MP3, AudioFormat.FLAC, AudioFormat.WAV, AudioFormat.ORIGINAL -> "bestaudio/best"
                    }
                }
            }
            DownloadMode.VIDEO -> {
                if (!request.formatId.isNullOrBlank()) {
                    "${request.formatId}+bestaudio/${request.formatId}/best"
                } else {
                    val maxH = request.targetHeight
                    when (request.qualityPreference) {
                        QualityPreference.BEST_QUALITY -> {
                            if (maxH != null && maxH > 0) {
                                "bestvideo[height<=$maxH]+bestaudio/best[height<=$maxH]/best"
                            } else {
                                "bestvideo+bestaudio/best"
                            }
                        }
                        QualityPreference.COMPATIBILITY -> {
                            val hClause = if (maxH != null && maxH > 0) "[height<=$maxH]" else ""
                            "bestvideo$hClause[ext=mp4][vcodec^=avc]+bestaudio[ext=m4a]/bestvideo$hClause[ext=mp4]+bestaudio[ext=m4a]/best$hClause[ext=mp4]/best$hClause/best"
                        }
                        QualityPreference.SMALLEST_SIZE -> {
                            val hClause = if (maxH != null && maxH > 0) "[height<=$maxH]" else ""
                            "worstvideo$hClause+worstaudio/worst$hClause/best"
                        }
                        QualityPreference.ORIGINAL -> {
                            if (maxH != null && maxH > 0) {
                                "bestvideo[height<=$maxH]+bestaudio/best[height<=$maxH]/best"
                            } else {
                                "bestvideo+bestaudio/best"
                            }
                        }
                        QualityPreference.CUSTOM -> {
                            val hClause = if (maxH != null && maxH > 0) "[height<=$maxH]" else ""
                            when (request.videoContainer) {
                                VideoContainer.MP4 -> "bestvideo$hClause[ext=mp4]+bestaudio[ext=m4a]/bestvideo$hClause+bestaudio/best$hClause/best"
                                VideoContainer.WEBM -> "bestvideo$hClause[ext=webm]+bestaudio[ext=webm]/bestvideo$hClause+bestaudio/best$hClause/best"
                                VideoContainer.MKV, VideoContainer.AUTO -> "bestvideo$hClause+bestaudio/best$hClause/best"
                            }
                        }
                    }
                }
            }
        }
    }

    fun buildFormatLabel(request: DownloadRequest): String {
        return when (request.mode) {
            DownloadMode.AUDIO -> {
                val ext = if (request.audioFormat == AudioFormat.ORIGINAL) "原始音频" else request.audioFormat.name
                if (request.audioFormat in listOf(AudioFormat.FLAC, AudioFormat.WAV, AudioFormat.ORIGINAL)) {
                    "音频 · $ext"
                } else {
                    "音频 · $ext (${request.audioQualityKbps}k)"
                }
            }
            DownloadMode.VIDEO -> {
                val q = when {
                    !request.formatId.isNullOrBlank() -> "格式 #${request.formatId}"
                    request.targetHeight != null -> "${request.targetHeight}P"
                    else -> request.qualityPreference.displayNameZh
                }
                val c = if (request.videoContainer == VideoContainer.AUTO) "" else " · ${request.videoContainer.name}"
                "视频 · $q$c"
            }
        }
    }

    fun resolveOutputContainer(request: DownloadRequest): String {
        return when (request.mode) {
            DownloadMode.AUDIO -> request.audioFormat.extension.ifBlank { "m4a" }
            DownloadMode.VIDEO -> request.videoContainer.extension.ifBlank { "mp4" }
        }
    }
}
