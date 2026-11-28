package com.tm.calemicrime.client.screen;

import com.mojang.blaze3d.vertex.PoseStack;
import com.tm.calemicrime.api.screen.ScreenBase;
import com.tm.calemicrime.blockentity.BlockEntityRadiationProjector;
import com.tm.calemicrime.blockentity.RadiationProjectorAccess;
import com.tm.calemicrime.packet.CCPacketHandler;
import com.tm.calemicrime.packet.PacketRadiationProjector;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class ScreenRadiationProjectorOptions extends ScreenBase {

    private final BlockEntityRadiationProjector radiationProjector;

    private EditBox regionOffsetXBox;
    private EditBox regionOffsetYBox;
    private EditBox regionOffsetZBox;

    private EditBox regionSizeXBox;
    private EditBox regionSizeYBox;
    private EditBox regionSizeZBox;

    private EditBox radiationStrengthBox;

    public ScreenRadiationProjectorOptions(Player player, InteractionHand hand, BlockEntityRadiationProjector radiationProjector) {
        super(player, hand);
        this.radiationProjector = radiationProjector;
    }

    @Override
    protected void init() {
        super.init();

        int editBoxXOffset = -45;
        int editBoxYOffset = -12;
        int editBoxXSpace = 45;
        int editBoxYSpace = 30;

        regionOffsetXBox = initField(radiationProjector.getRegionOffset().x, editBoxXOffset, editBoxYOffset);
        regionOffsetYBox = initField(radiationProjector.getRegionOffset().y, editBoxXOffset + editBoxXSpace, editBoxYOffset);
        regionOffsetZBox = initField(radiationProjector.getRegionOffset().z, editBoxXOffset + editBoxXSpace * 2, editBoxYOffset);

        regionSizeXBox = initField(radiationProjector.getRegionSize().x, editBoxXOffset, editBoxYOffset + editBoxYSpace);
        regionSizeYBox = initField(radiationProjector.getRegionSize().y, editBoxXOffset + editBoxXSpace, editBoxYOffset + editBoxYSpace);
        regionSizeZBox = initField(radiationProjector.getRegionSize().z, editBoxXOffset + editBoxXSpace * 2, editBoxYOffset + editBoxYSpace);

        radiationStrengthBox = initField(radiationProjector.getRadiationStrength(), editBoxXOffset, editBoxYOffset + (editBoxYSpace * 2));
    }

    private EditBox initField (int value, int x, int y) {

        if (minecraft != null) {
            EditBox editBox = new EditBox(minecraft.font, getScreenX() + x - 20, getScreenY() + y - 7, 40, 12, Component.literal(""));
            addWidget(editBox);
            editBox.setMaxLength(15);
            editBox.setValue("" + value);
            return editBox;
        }

        return null;
    }

    private EditBox initField (float value, int x, int y) {

        if (minecraft != null) {
            EditBox editBox = new EditBox(minecraft.font, getScreenX() + x - 20, getScreenY() + y - 7, 40, 12, Component.literal(""));
            addWidget(editBox);
            editBox.setMaxLength(15);
            editBox.setValue("" + value);
            return editBox;
        }

        return null;
    }

    private void confirmEditBoxes() {

        int offsetX = parseInteger(regionOffsetXBox.getValue());
        int offsetY = parseInteger(regionOffsetYBox.getValue());
        int offsetZ = parseInteger(regionOffsetZBox.getValue());

        int edgeX = parseInteger(regionSizeXBox.getValue());
        int edgeY = parseInteger(regionSizeYBox.getValue());
        int edgeZ = parseInteger(regionSizeZBox.getValue());

        float radiationStrength = parseFloat(radiationStrengthBox.getValue());

        regionOffsetXBox.setValue("" + offsetX);
        regionOffsetYBox.setValue("" + offsetY);
        regionOffsetZBox.setValue("" + offsetZ);

        regionSizeXBox.setValue("" + edgeX);
        regionSizeYBox.setValue("" + edgeY);
        regionSizeZBox.setValue("" + edgeZ);

        radiationStrengthBox.setValue("" + radiationStrength);

        BlockPos offset = new BlockPos(offsetX, offsetY, offsetZ);
        BlockPos edge = new BlockPos(edgeX, edgeY, edgeZ);

        if (!RadiationProjectorAccess.validConfiguration(radiationProjector.getBlockPos(), offset, edge, radiationStrength)) {
            player.displayClientMessage(Component.literal("Invalid radiation region or strength"), true);
            return;
        }
        CCPacketHandler.INSTANCE.sendToServer(new PacketRadiationProjector("syncregion", radiationProjector.getBlockPos(), offset, edge, radiationStrength));
    }

    private int parseInteger(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException numberformatexception) {
            return 0;
        }
    }

    private float parseFloat(String value) {
        try {
            return Float.parseFloat(value);
        } catch (NumberFormatException numberformatexception) {
            return 0;
        }
    }

    @Override
    public void tick() {
        super.tick();

    }

    @Override
    protected void drawGuiBackground(PoseStack poseStack, int mouseX, int mouseY) {}

    @Override
    protected void drawGuiForeground(PoseStack poseStack, int mouseX, int mouseY) {

        regionOffsetXBox.render(getGraphics(), mouseX, mouseY, 0);
        regionOffsetYBox.render(getGraphics(), mouseX, mouseY, 0);
        regionOffsetZBox.render(getGraphics(), mouseX, mouseY, 0);

        regionSizeXBox.render(getGraphics(), mouseX, mouseY, 0);
        regionSizeYBox.render(getGraphics(), mouseX, mouseY, 0);
        regionSizeZBox.render(getGraphics(), mouseX, mouseY, 0);

        radiationStrengthBox.render(getGraphics(), mouseX, mouseY, 0);

        int editBoxYOffset = 11;

        MutableComponent regionOffsetText = Component.translatable("screen.regionprotector.txt.regionoffset");
        getGraphics().drawString(minecraft.font, regionOffsetText, regionOffsetXBox.getX(), regionOffsetXBox.getY() - editBoxYOffset, 0xFFFFFF);

        MutableComponent regionEdgeText = Component.translatable("screen.regionprotector.txt.regionsize");
        getGraphics().drawString(minecraft.font, regionEdgeText, regionSizeXBox.getX(), regionSizeXBox.getY() - editBoxYOffset, 0xFFFFFF);

        MutableComponent radiationStrengthText = Component.literal("Radiation Strength");
        getGraphics().drawString(minecraft.font, radiationStrengthText, radiationStrengthBox.getX(), radiationStrengthBox.getY() - editBoxYOffset, 0xFFFFFF);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {

        if (keyCode == 256) {
            onClose();
            return true;
        }

        if (keyCode == 257 || keyCode == 335) {
            confirmEditBoxes();
            setFocused(null);
            return true;
        }

        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        if (regionOffsetXBox != null) {
            confirmEditBoxes();
        }
        super.onClose();
    }

    @Override
    protected int getGuiSizeX() {
        return 0;
    }

    @Override
    protected int getGuiSizeY() {
        return 0;
    }

    @Override
    protected boolean canCloseWithInvKey() {
        return true;
    }

    @Override
    public boolean isPauseScreen () {
        return false;
    }
}
