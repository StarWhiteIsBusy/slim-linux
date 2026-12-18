package com.storm.shijuan.data

import coil.request.ImageRequest
import java.awt.image.BufferedImage
import java.io.File
import java.io.IOException
import javax.imageio.ImageIO

object JmPageDecoder {
    fun configure(request: ImageRequest.Builder, url: String) {
        // Desktop Coil 3 loads the downloaded/descrambled image directly.
    }

    fun restoreDownload(tempFile: File, strips: Int) {
        if (strips <= 0) return
        val src = ImageIO.read(tempFile) ?: throw IOException("无法解码 JM 图片: ${tempFile.name}")
        val width = src.width
        val height = src.height
        val output = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val g = output.createGraphics()
        try {
            val regularHeight = height / strips
            var top = 0
            for (i in 0 until strips) {
                val bottom = top + regularHeight + (if (i == 0) height % strips else 0)
                val sourceTop = height - bottom
                val stripHeight = bottom - top
                g.drawImage(
                    src,
                    0, top, width, bottom,
                    0, sourceTop, width, sourceTop + stripHeight,
                    null
                )
                top = bottom
            }
        } finally {
            g.dispose()
        }
        ImageIO.write(output, "jpg", tempFile)
    }
}
