package com.tm.calemicrime.integration.ceconomy;

import com.ashley.ceconomy.api.trade.TradeMatchProvider;
import com.tm.calemicrime.cannabis.*;
import com.tm.calemicrime.init.InitItems;
import net.minecraft.resources.ResourceLocation;
import java.util.*;

/** Prices and selects real cannabis variants; CEconomy owns validation, payment and consumption. */
public final class CannabisTradeProvider implements TradeMatchProvider {
    public static final ResourceLocation ID=ResourceLocation.fromNamespaceAndPath("calemicrime","cannabis");
    private final CannabisPriceTable prices;
    public CannabisTradeProvider(CannabisPriceTable prices) { this.prices=Objects.requireNonNull(prices); }
    @Override public String describe(Context context,net.minecraft.world.item.ItemStack stack) {
        var data=CannabisStacks.commercialData(stack);
        return data.displayName(CannabisCatalog.server())+" — "+data.grade().label()
                +(data.potencyVersion()==0?" (legacy)":"")+(data.byproduct()?" (leaf)":"");
    }
    @Override public Offer quote(Context context,List<Candidate> candidates,int requestedItems) {
        var template=context.template();
        if(!(template.is(InitItems.KUSH.get()) || template.is(InitItems.TEENTH_OF_KUSH.get())))
            return new Offer(List.of(),"Cannabis buyer requires dried Kush or bagged Kush template");
        if(requestedItems<1 || candidates.size()>41)throw new IllegalArgumentException("Invalid cannabis quote request");
        List<Selection> selected=new ArrayList<>();
        Map<String,Integer> description=new LinkedHashMap<>();
        int remaining=requestedItems;
        var catalogue=CannabisCatalog.server();
        for(var candidate:candidates) {
            var stack=candidate.stack();
            if(!stack.is(template.getItem()) || remaining==0)continue;
            var data=CannabisStacks.commercialData(stack);
            var price=prices.price(data,catalogue);if(price.isEmpty())continue;
            int count=Math.min(remaining,stack.getCount());
            if(count<=0)continue;
            selected.add(new Selection(candidate.slot(),count,price.getAsLong()));remaining-=count;
            String label=data.strainId()+" "+data.grade().label()+(data.potencyVersion()==0?" legacy":"")+(data.byproduct()?" leaf":"")+" @"+price.getAsLong();
            description.merge(label,count,Integer::sum);
        }
        StringJoiner label=new StringJoiner("; ");description.forEach((variant,count)->label.add(count+"x "+variant));
        String text=label.length()==0?"No eligible cannabis stock":label.toString();
        if(text.length()>128)text=text.substring(0,110)+"; "+description.size()+" variants";
        return new Offer(selected,text);
    }
}
