package com.tm.calemicrime.displaylink;

import com.google.common.collect.ImmutableList;
import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkContext;
import com.simibubi.create.content.redstone.displayLink.target.DisplayTargetStats;
import com.simibubi.create.foundation.gui.ModularGuiLineBuilder;
import com.simibubi.create.foundation.utility.CreateLang;
import com.ashley.ceconomy.api.currency.CurrencyHelper;
import com.ashley.ceconomy.block.entity.TradingPostBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;

public class TradingPostDisplaySource  extends DisplaySource {

    public TradingPostDisplaySource() {}

    @Override
    public List<MutableComponent> provideText(DisplayLinkContext displayLinkContext, DisplayTargetStats displayTargetStats) {

        List<MutableComponent> text = new ArrayList<>();

        if (displayLinkContext.getSourceBlockEntity() instanceof TradingPostBlockEntity post) {

            String tradeType = post.isBuyMode() ? "Buying: " : "Selling: ";
            text.add(Component.literal(tradeType + post.getTradeAmount() + "x " + post.getTradeStack().getDisplayName().getString()));
            text.add(Component.literal("Price: " + CurrencyHelper.formatCurrency(post.getTradePrice(), true).getString()));

            String locationLabel = displayLinkContext.sourceConfig().getString("Label");
            if (locationLabel.isEmpty()) {
                text.add(Component.literal("Location: " + post.getLocation().toString()));
            }

            else {
                text.add(Component.literal("Location: [" + locationLabel + "]"));
            }
        }

        return text;
    }

    @OnlyIn(Dist.CLIENT)
    public void initConfigurationWidgets(DisplayLinkContext context, ModularGuiLineBuilder builder, boolean isFirstLine) {
        if (isFirstLine) {
            this.addLabelingTextBox(builder);
        }
    }

    @OnlyIn(Dist.CLIENT)
    protected void addLabelingTextBox(ModularGuiLineBuilder builder) {
        builder.addTextInput(0, 137, (e, t) -> {
            e.setValue("");
            t.withTooltip(ImmutableList.of(CreateLang.translateDirect("display_source.label").withStyle((s) -> {
                return s.withColor(5476833);
            }), CreateLang.translateDirect("gui.schedule.lmb_edit").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC)));
        }, "Label");
    }
}

