package com.kuilunfuzhe.monvhua.magic.vision.network

import com.kuilunfuzhe.monvhua.magic.vision.VisionOptimizeIds
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload

/**
 * C2S: Client notifies server that the player opened the L2/L3 selection screen.
 * Server sends probabilistic warning messages to each target in the list.
 * @param targetNames List of player names currently in the caster's FOV.
 */
class PlayerVisionLookC2SPacket(
    val targetNames: List<String>
) : CustomPacketPayload {
    override fun type(): CustomPacketPayload.Type<*> = ID

    fun write(buf: FriendlyByteBuf) {
        buf.writeInt(targetNames.size)
        for (name in targetNames) {
            buf.writeUtf(name)
        }
    }

    companion object {
        val ID: CustomPacketPayload.Type<PlayerVisionLookC2SPacket> =
            CustomPacketPayload.Type(VisionOptimizeIds.PLAYER_VISION_LOOK)

        fun read(buf: FriendlyByteBuf): PlayerVisionLookC2SPacket {
            val count = buf.readInt()
            require(count in 0..256) { "Invalid vision target count" }
            val names = List(count) { buf.readUtf(128) }
            return PlayerVisionLookC2SPacket(names)
        }

        val STREAM_CODEC: StreamCodec<FriendlyByteBuf, PlayerVisionLookC2SPacket> =
            StreamCodec.ofMember({ packet, buf -> packet.write(buf) }, { buf -> read(buf) })
    }
}
