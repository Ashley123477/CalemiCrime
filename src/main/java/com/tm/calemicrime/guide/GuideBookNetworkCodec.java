package com.tm.calemicrime.guide;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Bounded binary representation of the parsed book, including every supported block kind. */
public final class GuideBookNetworkCodec {
    public static final int SCHEMA = 1;
    public static final int MAX_SNAPSHOT_BYTES = 512 * 1024;

    private GuideBookNetworkCodec() {}

    public static byte[] snapshot(GuideBook book) {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buffer.writeVarInt(SCHEMA);
            buffer.writeVarInt(book.categories().size());
            for (GuideCategory category : book.categories()) {
                text(buffer, category.id(), GuideEntry.MAX_ID_LENGTH);
                text(buffer, category.titleKey(), GuidePage.MAX_TITLE_KEY_LENGTH);
                buffer.writeInt(category.order());
                buffer.writeVarInt(category.entries().size());
                for (GuideEntry entry : category.entries()) {
                    text(buffer, entry.id(), GuideEntry.MAX_ID_LENGTH);
                    text(buffer, entry.titleKey(), GuidePage.MAX_TITLE_KEY_LENGTH);
                    buffer.writeVarInt(entry.pages().size());
                    for (GuidePage page : entry.pages()) {
                        text(buffer, page.titleKey(), GuidePage.MAX_TITLE_KEY_LENGTH);
                        buffer.writeVarInt(page.blocks().size());
                        for (GuideBlock block : page.blocks()) {
                            writeBlock(buffer, block);
                            if (buffer.readableBytes() > MAX_SNAPSHOT_BYTES) throw new IllegalArgumentException("Guide exceeds 512 KiB network limit");
                        }
                    }
                }
            }
            // Validate the wire model before publishing a new server snapshot.
            GuideBook decoded = read(buffer);
            if (!decoded.equals(book)) throw new IllegalArgumentException("Guide is not in canonical parsed form");
            byte[] bytes = new byte[buffer.writerIndex()];
            buffer.getBytes(0, bytes);
            return bytes;
        } finally { buffer.release(); }
    }

    public static GuideBook read(FriendlyByteBuf buffer) {
        if (buffer.readableBytes() > MAX_SNAPSHOT_BYTES || buffer.readVarInt() != SCHEMA) throw new DecoderException("Invalid guide size/schema");
        List<GuideCategory> categories = new ArrayList<>();
        Set<String> categoryIds = new HashSet<>();
        int categoryCount = count(buffer, 0, GuideCategory.MAX_CATEGORIES);
        for (int c = 0; c < categoryCount; c++) {
            String id = buffer.readUtf(GuideEntry.MAX_ID_LENGTH);
            String title = buffer.readUtf(GuidePage.MAX_TITLE_KEY_LENGTH);
            int order = buffer.readInt();
            List<GuideEntry> entries = new ArrayList<>();
            Set<String> entryIds = new HashSet<>();
            int entryCount = count(buffer, 1, GuideEntry.MAX_ENTRIES_PER_CATEGORY);
            for (int e = 0; e < entryCount; e++) {
                String entryId = buffer.readUtf(GuideEntry.MAX_ID_LENGTH);
                String entryTitle = buffer.readUtf(GuidePage.MAX_TITLE_KEY_LENGTH);
                List<GuidePage> pages = new ArrayList<>();
                int pageCount = count(buffer, 1, GuidePage.MAX_PAGES_PER_ENTRY);
                for (int p = 0; p < pageCount; p++) {
                    String pageTitle = buffer.readUtf(GuidePage.MAX_TITLE_KEY_LENGTH);
                    List<GuideBlock> blocks = new ArrayList<>();
                    int blockCount = count(buffer, 1, GuidePage.MAX_BLOCKS_PER_PAGE);
                    for (int b = 0; b < blockCount; b++) blocks.add(readBlock(buffer));
                    pages.add(GuidePage.parse(p, pageTitle, blocks).getOrThrow(DecoderException::new));
                }
                GuideEntry entry = GuideEntry.parse(entryId, entryTitle, pages).getOrThrow(DecoderException::new);
                if (!entryIds.add(entry.id())) throw new DecoderException("Duplicate guide entry");
                entries.add(entry);
            }
            GuideCategory category = GuideCategory.parse(id, title, order, entries).getOrThrow(DecoderException::new);
            if (!categoryIds.add(category.id())) throw new DecoderException("Duplicate guide category");
            categories.add(category);
        }
        if (buffer.isReadable()) throw new DecoderException("Trailing guide data");
        return GuideBook.of(categories);
    }

    private static void writeBlock(FriendlyByteBuf buffer, GuideBlock block) {
        switch (block) {
            case GuideBlock.Heading value -> { buffer.writeByte(0); text(buffer, value.text(), GuideBlock.MAX_TEXT_LENGTH); }
            case GuideBlock.Paragraph value -> { buffer.writeByte(1); text(buffer, value.text(), GuideBlock.MAX_TEXT_LENGTH); }
            case GuideBlock.Bullet value -> { buffer.writeByte(2); text(buffer, value.text(), GuideBlock.MAX_TEXT_LENGTH); }
            case GuideBlock.Callout value -> { buffer.writeByte(3); text(buffer, value.variant(), 7); text(buffer, value.text(), GuideBlock.MAX_TEXT_LENGTH); }
            case GuideBlock.Item value -> { buffer.writeByte(4); text(buffer, value.itemId(), GuideBlock.MAX_ITEM_ID_LENGTH); text(buffer, value.text(), GuideBlock.MAX_TEXT_LENGTH); }
            case GuideBlock.Sequence value -> {
                buffer.writeByte(5);
                buffer.writeVarInt(value.itemIds().size());
                for (String id : value.itemIds()) text(buffer, id, GuideBlock.MAX_ITEM_ID_LENGTH);
                buffer.writeVarInt(value.labels().size());
                for (String label : value.labels()) text(buffer, label, GuideBlock.MAX_SEQUENCE_LABEL_LENGTH);
            }
        }
    }

    private static GuideBlock readBlock(FriendlyByteBuf buffer) {
        String kind, variant = null, text = null, item = null;
        List<String> items = null, labels = null;
        switch (buffer.readUnsignedByte()) {
            case 0 -> { kind = GuideBlock.HEADING; text = buffer.readUtf(GuideBlock.MAX_TEXT_LENGTH); }
            case 1 -> { kind = GuideBlock.PARAGRAPH; text = buffer.readUtf(GuideBlock.MAX_TEXT_LENGTH); }
            case 2 -> { kind = GuideBlock.BULLET; text = buffer.readUtf(GuideBlock.MAX_TEXT_LENGTH); }
            case 3 -> { kind = GuideBlock.CALLOUT; variant = buffer.readUtf(7); text = buffer.readUtf(GuideBlock.MAX_TEXT_LENGTH); }
            case 4 -> { kind = GuideBlock.ITEM; item = buffer.readUtf(GuideBlock.MAX_ITEM_ID_LENGTH); text = buffer.readUtf(GuideBlock.MAX_TEXT_LENGTH); }
            case 5 -> {
                kind = GuideBlock.SEQUENCE;
                items = strings(buffer, 1, GuideBlock.MAX_SEQUENCE_ITEMS, GuideBlock.MAX_ITEM_ID_LENGTH);
                List<String> readLabels = strings(buffer, 0, GuideBlock.MAX_SEQUENCE_ITEMS, GuideBlock.MAX_SEQUENCE_LABEL_LENGTH);
                labels = readLabels.isEmpty() ? null : readLabels;
            }
            default -> throw new DecoderException("Unknown guide block kind");
        }
        return GuideBlock.parse(kind, variant, text, item, items, labels).getOrThrow(DecoderException::new);
    }

    private static List<String> strings(FriendlyByteBuf buffer, int min, int max, int length) {
        int count = count(buffer, min, max);
        List<String> result = new ArrayList<>(count);
        for (int i = 0; i < count; i++) result.add(buffer.readUtf(length));
        return result;
    }

    private static int count(FriendlyByteBuf buffer, int min, int max) {
        int value = buffer.readVarInt();
        if (value < min || value > max) throw new DecoderException("Invalid guide collection size: " + value);
        return value;
    }

    private static void text(FriendlyByteBuf buffer, String value, int max) { buffer.writeUtf(value, max); }
}
