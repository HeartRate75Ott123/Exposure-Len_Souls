package com.plumejade.lensouls.training;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.plumejade.lensouls.LenSouls;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** 玩家教学进度与进入前回归坐标持久化附件。 */
public final class TrainingAttachments {

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, LenSouls.MODID);

    public record Data(
            int completedMask,
            boolean hasReturnPoint,
            String returnDim,
            double returnX,
            double returnY,
            double returnZ,
            float returnYaw,
            float returnPitch,
            int seenBriefingMask,
            boolean suppressBriefing
    ) {
        public static final Data EMPTY = new Data(0, false, "minecraft:overworld", 0.5, 64.0, 0.5, 0f, 0f, 0, false);

        public static final Codec<Data> CODEC = RecordCodecBuilder.create(inst -> inst.group(
                Codec.INT.fieldOf("completedMask").forGetter(Data::completedMask),
                Codec.BOOL.fieldOf("hasReturnPoint").forGetter(Data::hasReturnPoint),
                Codec.STRING.fieldOf("returnDim").forGetter(Data::returnDim),
                Codec.DOUBLE.fieldOf("returnX").forGetter(Data::returnX),
                Codec.DOUBLE.fieldOf("returnY").forGetter(Data::returnY),
                Codec.DOUBLE.fieldOf("returnZ").forGetter(Data::returnZ),
                Codec.FLOAT.fieldOf("returnYaw").forGetter(Data::returnYaw),
                Codec.FLOAT.fieldOf("returnPitch").forGetter(Data::returnPitch),
                Codec.INT.optionalFieldOf("seenBriefingMask", 0).forGetter(Data::seenBriefingMask),
                Codec.BOOL.optionalFieldOf("suppressBriefing", false).forGetter(Data::suppressBriefing)
        ).apply(inst, Data::new));

        public boolean hasSeenBriefing(int moduleIndex) {
            return (seenBriefingMask & (1 << moduleIndex)) != 0;
        }

        public Data withCompleted(int moduleIndex) {
            return new Data(completedMask | (1 << moduleIndex), hasReturnPoint, returnDim,
                    returnX, returnY, returnZ, returnYaw, returnPitch, seenBriefingMask, suppressBriefing);
        }

        public Data withReturnPoint(String dim, double x, double y, double z, float yaw, float pitch) {
            return new Data(completedMask, true, dim, x, y, z, yaw, pitch, seenBriefingMask, suppressBriefing);
        }

        public Data withoutReturnPoint() {
            return new Data(completedMask, false, returnDim, returnX, returnY, returnZ, returnYaw, returnPitch,
                    seenBriefingMask, suppressBriefing);
        }

        public Data withSeenBriefing(int moduleIndex) {
            return new Data(completedMask, hasReturnPoint, returnDim,
                    returnX, returnY, returnZ, returnYaw, returnPitch,
                    seenBriefingMask | (1 << moduleIndex), suppressBriefing);
        }

        public Data withSuppressBriefing(boolean suppress) {
            return new Data(completedMask, hasReturnPoint, returnDim,
                    returnX, returnY, returnZ, returnYaw, returnPitch,
                    seenBriefingMask, suppress);
        }
    }

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Data>> TRAINING_DATA =
            ATTACHMENTS.register("training_data", () ->
                    AttachmentType.builder(() -> Data.EMPTY)
                            .serialize(Data.CODEC)
                            .copyOnDeath()
                            .build());

    private TrainingAttachments() {}

    public static void register(IEventBus modEventBus) {
        ATTACHMENTS.register(modEventBus);
    }
}
