package com.huskerdev.stdlibx.display

import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

enum class VideoInterface {
    UNDEFINED,
    DVI,
    HDMI,
    MDDI,
    DISPLAY_PORT
}

data class EDID(
    val bytes: ByteArray
) {
    private val isEdid14 = bytes.intAt(18) == 1 && bytes.intAt(19) >= 4
    private val weekCode = bytes.intAt(16)
    private val yearOffset = bytes.intAt(17)
    private val isModelYear = isEdid14 && weekCode == 0xFF

    val manufacturerId: String
        get() {
            val third = (bytes[9].toInt() and 0b00011111)
            val second = (bytes[8].toInt() and 0b00000011 shl 3) or (bytes[9].toInt() and 0b11100000 shr 5)
            val first = (bytes[8].toInt() and 0b01111100 shr 2)

            return "${(first + 64).toChar()}${(second + 64).toChar()}${(third + 64).toChar()}"
        }

    val modelYear: Int?
        get() = if (isModelYear && yearOffset >= 0x10) 1990 + yearOffset else null

    val manufactureYear: Int?
        get() {
            return if (weekCode > 54 || (weekCode == 0 && yearOffset == 0) ||
                (isEdid14 && yearOffset < 0x10)
            ) null else 1990 + yearOffset
        }

    val manufactureWeek: Int?
        get() = weekCode.takeIf { it in 1..54 }

    val manufactureDate: Instant?
        get() {
            val year = manufactureYear ?: return null
            val week = manufactureWeek ?: return null
            return instantFrom(year, week - 1)
        }

    val productId: String
        get() = ((bytes.intAt(11) shl 8) or bytes.intAt(10))
            .toString(16)
            .padStart(4, '0')

    val serialNumber: String?
        get() {
            val value = (15 downTo 12).joinToString("") { i ->
                (bytes[i].toInt() and 0xFF)
                    .toString(16)
                    .padStart(2, '0')
            }
            return if(value == "00000000") null else value
        }

    val isDigital: Boolean
        get() = (bytes[20].toInt() and 0b10000000).toUByte() == 0b10000000.toUByte()

    val videoInterface: VideoInterface
        get() {
            if (!isDigital) return VideoInterface.UNDEFINED

            // EDID 1.4 interface code
            if (isEdid14) {
                when (bytes.intAt(20) and 0x0F) {
                    1 -> return VideoInterface.DVI
                    2, 3 -> return VideoInterface.HDMI
                    4 -> return VideoInterface.MDDI
                    5 -> return VideoInterface.DISPLAY_PORT
                }
            }

            // Iterate over complete extensions
            val count = minOf(bytes.intAt(126), bytes.size / 128 - 1)
            for (i in 1..count) {
                val base = i * 128
                if (bytes.intAt(base) != 0x02 || bytes.intAt(base + 1) < 3) continue

                // CTA data blocks end at the DTD offset
                val end = bytes.intAt(base + 2)
                if (end !in 4..127) continue

                var pos = 4
                while (pos < end) {
                    val header = bytes.intAt(base + pos)
                    val length = header and 0x1F
                    val next = pos + 1 + length
                    if (next > end) break

                    // Vendor-Specific Data Block starts with a 3-byte OUI
                    if ((header shr 5) == 3 && length >= 3) {
                        val p = base + pos + 1
                        val oui = bytes.intAt(p) or
                                (bytes.intAt(p + 1) shl 8) or
                                (bytes.intAt(p + 2) shl 16)

                        // HDMI Licensing, LLC or HDMI Forum
                        if (oui == 0x000C03 || oui == 0xC45DD8) {
                            return VideoInterface.HDMI
                        }
                    }
                    pos = next
                }
            }
            return VideoInterface.UNDEFINED
        }

    val version: String
        get() = "${bytes[18]}.${bytes[19]}"

    val mmWidth: Int
        get() {
            return if(bytes.intAt(54) or bytes.intAt(55) != 0)
                bytes.intAt(54 + 12) or (bytes.intAt(54 + 14) and 0b11110000 shl 4)
            else bytes.intAt(21) * 10
        }

    val mmHeight: Int
        get() {
            return if(bytes.intAt(54) or bytes.intAt(55) != 0)
                bytes.intAt(54 + 13) or (bytes.intAt(54 + 14) and 0b00001111 shl 8)
            else bytes.intAt(22) * 10
        }

    val name: String
        get() {
            for (i in 54..108 step 18) {
                if (bytes.intAt(i) != 0 || bytes.intAt(i + 1) != 0 ||
                    bytes.intAt(i + 2) != 0 || bytes.intAt(i + 3) != 0xFC ||
                    bytes.intAt(i + 4) != 0
                ) continue

                return buildString {
                    for (pos in i + 5 until i + 18) {
                        val byte = bytes.intAt(pos)
                        if (byte == 0x0A) break
                        append(byte.toChar())
                    }
                }
            }
            return "Display"
        }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        return other != null &&
                this::class == other::class &&
                bytes.contentEquals((other as EDID).bytes)
    }

    override fun hashCode(): Int = bytes.contentHashCode()
}

private fun ByteArray.intAt(i: Int) = this[i].toInt() and 0xFF

private fun instantFrom(year: Int, week: Int): Instant {
    val y = year - 1
    val era = (if (y >= 0) y else y - 399) / 400
    val yoe = y - era * 400
    val doe = yoe * 365 + yoe / 4 - yoe / 100 + 306
    val daysSinceEpoch = era * 146_097L + doe - 719_468L

    val jan1TargetYear = Instant.fromEpochSeconds(daysSinceEpoch * 86_400L)
    return jan1TargetYear + (week * 7).days
}