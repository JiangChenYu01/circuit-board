package cn.blockforge.generated.circuitboard;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * 电路板物品里存的「板子设计」：面板画了什么、是几号板、已经复制过几份。
 *
 * <p>一块板子拆下来会原样掉回自己这块板（线路不会丢），用复制电路板复制出来的复制品也靠它
 * 把面板内容带走，所以放下去的时候和原来一模一样。</p>
 */
public final class BoardDesign {
    /** 存在物品自定义数据里的键名。 */
    private static final String KEY = "circuit_board_design";
    /** 当前存档格式：格子按「非空 (index<<8 | value)」稀疏存放，空板几乎不占字节。 */
    private static final int FORMAT_SPARSE = 2;

    /** cells 是面板数据，flies 是面板上的飞线，number 是板号，copies 是这块板已经复制过几份。 */
    public record Data(int[] cells, int[] flies, int number, int copies) {
    }

    private BoardDesign() {
    }

    /** 把运行时密排 cells 编成稀疏数组，只保留非空格。 */
    public static int[] encodeSparse(int[] cells) {
        if (cells == null) {
            return new int[0];
        }
        int count = 0;
        for (int i = 0; i < BoardData.CELL_COUNT; i++) {
            if (BoardData.get(cells, i) != 0) {
                count++;
            }
        }
        int[] data = new int[count];
        int at = 0;
        for (int i = 0; i < BoardData.CELL_COUNT; i++) {
            int value = BoardData.get(cells, i);
            if (value != 0) {
                data[at++] = (i << 8) | value;
            }
        }
        return data;
    }

    /** 把稀疏数组还原成运行时密排 cells。 */
    public static int[] decodeSparse(int[] sparse) {
        int[] cells = BoardData.emptyCells();
        if (sparse == null) {
            return cells;
        }
        for (int packed : sparse) {
            int index = packed >>> 8;
            int value = packed & 0xFF;
            if (index >= 0 && index < BoardData.CELL_COUNT && value != 0) {
                BoardData.set(cells, index, value);
            }
        }
        return cells;
    }

    /** 旧 16x16 的飞线两端格子下标要换算到 32x32。 */
    public static int[] upgradeFlies(int[] flies) {
        if (flies == null) {
            return null;
        }
        int[] out = flies.clone();
        for (int i = 0; i < out.length; i++) {
            out[i] = BoardData.upgradeCellIndex(out[i]);
        }
        return out;
    }

    /** 造一块带设计的电路板物品；copyIndex > 0 时名字叫「N号电路板复制品M」。 */
    public static ItemStack createStack(int number, int copies, int[] cells, int[] flies, int copyIndex) {
        ItemStack stack = new ItemStack(ModRegistry.CIRCUIT_BOARD_ITEM.get());
        CompoundTag design = new CompoundTag();
        design.putInt("format", FORMAT_SPARSE);
        design.putIntArray("cells_v2", encodeSparse(cells));
        design.putIntArray("flies", flies == null ? new int[0] : flies.clone());
        design.putInt("number", number);
        design.putInt("copies", copies);
        design.putInt("copy", copyIndex);
        CompoundTag root = new CompoundTag();
        root.put(KEY, design);
        CustomData.set(DataComponents.CUSTOM_DATA, stack, root);
        if (copyIndex > 0) {
            stack.set(DataComponents.CUSTOM_NAME,
                    Component.translatable("item.circuit_board.copy_name", number, copyIndex));
        }
        return stack;
    }

    /** 读物品里的设计；普通（没设计）的电路板返回 null。 */
    public static Data read(ItemStack stack) {
        CustomData custom = stack.get(DataComponents.CUSTOM_DATA);
        if (custom == null) {
            return null;
        }
        CompoundTag root = custom.copyTag();
        if (!root.contains(KEY)) {
            return null;
        }
        CompoundTag design = root.getCompoundOrEmpty(KEY);
        int format = design.getIntOr("format", 1);
        int[] cells;
        if (format >= FORMAT_SPARSE) {
            int[] sparse = design.getIntArray("cells_v2").orElse(null);
            cells = sparse == null ? null : decodeSparse(sparse);
        } else {
            int[] old = design.getIntArray("cells").orElse(null);
            if (old != null && old.length == BoardData.LEGACY_INT_COUNT) {
                cells = BoardData.upgradeFrom16(old);
            } else if (old != null && old.length == BoardData.LEGACY_NIBBLE_INT_COUNT) {
                cells = BoardData.fromLegacy(old);
            } else {
                cells = null;
            }
        }
        int[] flies = design.getIntArray("flies").orElse(null);
        if (flies != null && flies.length % 2 != 0) {
            flies = null;
        } else if (flies != null && format < FORMAT_SPARSE) {
            flies = upgradeFlies(flies);
        }
        return new Data(cells, flies, design.getIntOr("number", 0), design.getIntOr("copies", 0));
    }
}
