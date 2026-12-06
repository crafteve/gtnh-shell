package io.github.gtnhshell.kernel.console;

import java.util.UUID;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

/**
 * 控制台方块实体。
 *
 * <p>
 * 这一版只承载渲染与身份令牌；绑定表、变更记录与同步在后续接上。
 * 令牌存在方块实体里，跟着方块走，调用方用它指定「用哪个控制台执行」。
 */
public class TileConsole extends TileEntity {

    /** 控制台身份令牌。 */
    private String consoleId = "";

    /**
     * 控制台身份令牌，首次访问时生成并存档。
     *
     * @return 非空令牌
     */
    public String consoleId() {
        if (consoleId == null || consoleId.isEmpty()) {
            consoleId = UUID.randomUUID()
                .toString();
            markDirty();
        }
        return consoleId;
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setString("consoleId", consoleId());
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        consoleId = tag.getString("consoleId");
    }
}
