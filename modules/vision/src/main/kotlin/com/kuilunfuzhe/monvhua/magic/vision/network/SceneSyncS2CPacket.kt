package com.kuilunfuzhe.monvhua.magic.vision.network

import com.kuilunfuzhe.monvhua.magic.vision.VisionOptimizeIds
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload

class SceneSyncS2CPacket(val running: Boolean) : CustomPacketPayload {
    override fun type(): CustomPacketPayload.Type<*> = ID

    fun write(buf: FriendlyByteBuf) {
        buf.writeBoolean(running)
    }

    companion object {
        val ID: CustomPacketPayload.Type<SceneSyncS2CPacket> =
            CustomPacketPayload.Type(VisionOptimizeIds.SCENE_SYNC)

        fun read(buf: FriendlyByteBuf): SceneSyncS2CPacket =
            SceneSyncS2CPacket(buf.readBoolean())

        val STREAM_CODEC: StreamCodec<FriendlyByteBuf, SceneSyncS2CPacket> =
            StreamCodec.ofMember({ packet, buf -> packet.write(buf) }, { buf -> read(buf) })
    }
}
