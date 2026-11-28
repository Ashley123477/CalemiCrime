package com.tm.calemicrime.client.screen;

import com.mojang.blaze3d.vertex.PoseStack;
import com.tm.calemicrime.api.helper.SoundHelper;
import com.tm.calemicrime.api.screen.ScreenBase;
import com.tm.calemicrime.packet.CCPacketHandler;
import com.tm.calemicrime.packet.PacketGiveLootReward;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.locale.Language;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.fml.ModList;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.UUID;

@OnlyIn(Dist.CLIENT)
public class ScreenLootBox extends ScreenBase {

    private final UUID sessionId;
    private final ItemStack[] stacks;
    private final int[] rarities;
    private boolean redemptionRequested;

    private int lastIndex;

    private double time = 0;

    private static final int ITEM_PIXELS = 16;
    private static final float ITEM_SCALE = 4.0F;
    private static final int LABEL_GAP = 12;
    private static final int LINE_GAP = 4;
    private static final int EDGE_MARGIN = 12;

    public ScreenLootBox(Player player, UUID sessionId, ItemStack[] stacks, int[] rarities) {
        super(player, InteractionHand.MAIN_HAND);
        this.sessionId = sessionId;
        this.stacks = stacks;
        this.rarities = rarities;
    }

    @Override
    protected void init() {
        super.init();
        SoundHelper.playAtPlayer(player, SoundEvents.ENDER_CHEST_OPEN, 1, 1);
    }

    @Override
    public void tick() {
        super.tick();
        time++;
    }

    @Override
    protected void drawGuiBackground(PoseStack poseStack, int mouseX, int mouseY) {}

    @Override
    protected void drawGuiForeground(PoseStack poseStack, int mouseX, int mouseY) {

        if (stacks == null || rarities == null) {
            return;
        }

        double offset = (Math.pow(1.04F, -time) * 700) - 704;

        var font = Minecraft.getInstance().font;
        int lineStep = font.lineHeight + LINE_GAP;
        int labelHeight = 2 * lineStep + font.lineHeight;
        // These are the same displayed icon dimensions used by renderItem below.
        float iconScale = Math.min(ITEM_SCALE, Math.max(1.0F,
                (height - 2 * EDGE_MARGIN - LABEL_GAP - labelHeight) / (float) ITEM_PIXELS));
        int iconHeight = (int) Math.ceil(ITEM_PIXELS * iconScale);
        int carouselTop = Math.max(EDGE_MARGIN,
                Math.min(getScreenY(), height - EDGE_MARGIN - labelHeight - LABEL_GAP - iconHeight));
        int carouselBottom = carouselTop + iconHeight;

        for (int i = 0; i < stacks.length; i++) {

            double x = (getScreenX() + i * 64) + offset;

            ItemStack visual = stacks[i].copy();

            MutableComponent component = Component.literal("x" + visual.getCount());

            if (stacks[i].getCount() > 1) {
                poseStack.pushPose();
                poseStack.translate(x + 5 * iconScale, carouselTop + 5 * iconScale, 150);
                getGraphics().drawCenteredString(Minecraft.getInstance().font, component, 0, 0, 0xFFFFFF);
                poseStack.popPose();
            }

            visual.setCount(1);
            renderItem(visual, x, carouselTop, iconScale);
        }

        int index = (int)(-offset + 32) / 64;

        if (index >= stacks.length) {
            index = 0;
        }

        ItemStack currentStack = stacks[index];

        String rewardString = switch (rarities[index]) {
            case (0) -> "Common";
            case (1) -> ChatFormatting.GREEN + "Uncommon";
            case (2) -> ChatFormatting.BLUE + "Rare";
            case (3) -> ChatFormatting.RED + "Super Rare";
            case (4) -> ChatFormatting.GOLD + "" + ChatFormatting.BOLD + "Legendary";
            default -> "";
        };

        rewardString += " Reward";

        int labelTop = carouselBottom + LABEL_GAP;
        int labelWidth = Math.max(1, width - 2 * EDGE_MARGIN);
        drawLabel(Component.literal(rewardString), labelTop, labelWidth);
        drawLabel(currentStack.getHoverName(), labelTop + lineStep, labelWidth);
        String modId = currentStack.getItem().getCreatorModId(currentStack);
        String modName = ModList.get().getModContainerById(modId)
                .map(container -> container.getModInfo().getDisplayName()).orElse(modId);
        drawLabel(Component.literal(modName), labelTop + 2 * lineStep, labelWidth);

        if (index != lastIndex) {
            lastIndex = index;
            SoundHelper.playAtPlayer(player, SoundEvents.UI_BUTTON_CLICK.value(), 1, 1);
        }

        if (time >= 140) {
            requestReward();
            Minecraft.getInstance().setScreen(null);
            SoundHelper.playAtPlayer(player, SoundEvents.PLAYER_LEVELUP, 1, 1);
        }
    }

    private void requestReward() {
        var connection = Minecraft.getInstance().getConnection();
        if (!redemptionRequested && connection != null && Minecraft.getInstance().player == player) {
            redemptionRequested = true;
            CCPacketHandler.INSTANCE.sendToServer(new PacketGiveLootReward(sessionId));
        }
    }

    @Override
    public void onClose() {
        requestReward();
        super.onClose();
    }

    @Override
    public void removed() {
        // setScreen (death, another menu, etc.) bypasses onClose. Redemption is idempotent
        // here and on the server, including normal completion followed by removal.
        requestReward();
        super.removed();
    }

    protected void renderItem(ItemStack stack, double x, double y) {
        renderItem(stack, x, y, ITEM_SCALE);
    }

    private void renderItem(ItemStack stack, double x, double y, float scale) {
        PoseStack poseStack = getGraphics().pose();
        poseStack.pushPose();
        poseStack.translate(x, y, 100.0F);
        poseStack.scale(scale, scale, scale);
        getGraphics().renderItem(stack, 0, 0);
        poseStack.popPose();
    }

    private void drawLabel(Component text, int y, int maxWidth) {
        var font = Minecraft.getInstance().font;
        FormattedCharSequence displayed = text.getVisualOrderText();
        if (font.width(text) > maxWidth) {
            Component ellipsis = Component.literal("…");
            displayed = Language.getInstance().getVisualOrder(FormattedText.composite(
                    font.substrByWidth(text, Math.max(0, maxWidth - font.width(ellipsis))), ellipsis));
        }
        getGraphics().drawCenteredString(font, displayed, width / 2, y, 0xFFFFFF);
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
    public boolean shouldCloseOnEsc() {
        return player.isCreative();
    }

    @Override
    protected boolean canCloseWithInvKey() {
        return false;
    }

    @Override
    public boolean isPauseScreen () {
        return false;
    }
}
