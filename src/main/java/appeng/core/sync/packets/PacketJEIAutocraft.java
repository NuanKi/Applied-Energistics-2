/*
 * This file is part of Applied Energistics 2.
 * Copyright (c) 2013 - 2014, AlgorithmX2, All rights reserved.
 *
 * Applied Energistics 2 is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Applied Energistics 2 is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with Applied Energistics 2.  If not, see <http://www.gnu.org/licenses/lgpl>.
 */

package appeng.core.sync.packets;


import appeng.core.AELog;
import appeng.core.sync.AppEngPacket;
import appeng.core.sync.network.INetworkInfo;
import appeng.core.sync.network.NetworkHandler;
import appeng.helpers.IJEIAutocraftContainer;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static appeng.helpers.ItemStackHelper.stackFromNBT;


public class PacketJEIAutocraft extends AppEngPacket {

    private static final String CRAFTS_KEY = "crafts";

    private final List<ItemStack[]> recipe;
    private final List<ItemStack> output;
    private final int crafts;

    public PacketJEIAutocraft(final ByteBuf stream) throws IOException {
        final NBTTagCompound comp = this.readRecipeTag(stream);
        if (comp != null) {
            this.recipe = this.readRecipe(comp);
            this.output = this.readOutputs(comp);
            this.crafts = comp.getInteger(CRAFTS_KEY);
        } else {
            this.recipe = null;
            this.output = null;
            this.crafts = 0;
        }
    }

    public PacketJEIAutocraft(final NBTTagCompound recipe, final int crafts) throws IOException {
        final ByteBuf data = Unpooled.buffer();

        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        final DataOutputStream outputStream = new DataOutputStream(bytes);

        data.writeInt(this.getPacketID());

        recipe.setInteger(CRAFTS_KEY, crafts);
        CompressedStreamTools.writeCompressed(recipe, outputStream);
        data.writeBytes(bytes.toByteArray());

        this.recipe = null;
        this.output = null;
        this.crafts = crafts;

        this.configureWrite(data);
    }

    @Override
    public void serverPacketData(final INetworkInfo manager, final AppEngPacket packet, final EntityPlayer player) {
        final EntityPlayerMP playerMP = (EntityPlayerMP) player;
        final Container container = playerMP.openContainer;

        int itemsCrafted = 0;
        if (this.crafts > 0 && container instanceof IJEIAutocraftContainer) {
            final PacketJEIRecipe transfer = new PacketJEIRecipe(this.recipe, this.output);
            transfer.serverPacketData(manager, transfer, player);
            if (transfer.wasTransferred()) {
                itemsCrafted = ((IJEIAutocraftContainer) container).craftFromJEI(player, this.crafts);
                container.detectAndSendChanges();
            }
        }

        try {
            NetworkHandler.instance().sendTo(new PacketJEIAutocraftResult(itemsCrafted > 0, itemsCrafted), playerMP);
        } catch (final IOException e) {
            AELog.debug(e);
        }
    }

    private NBTTagCompound readRecipeTag(final ByteBuf stream) throws IOException {
        final byte[] data = new byte[stream.readableBytes()];
        stream.getBytes(stream.readerIndex(), data);
        final ByteArrayInputStream bytes = new ByteArrayInputStream(data);
        return CompressedStreamTools.readCompressed(bytes);
    }

    private List<ItemStack[]> readRecipe(final NBTTagCompound comp) {
        final List<ItemStack[]> recipe = new ArrayList<>();

        for (int x = 0; comp.hasKey("#" + x); x++) {
            final NBTTagList list = comp.getTagList("#" + x, 10);
            if (list.tagCount() > 0) {
                recipe.add(new ItemStack[list.tagCount()]);
                for (int y = 0; y < list.tagCount(); y++) {
                    recipe.get(x)[y] = stackFromNBT(list.getCompoundTagAt(y));
                }
            } else {
                recipe.add(PacketJEIRecipe.emptyArray);
            }
        }

        return recipe;
    }

    private List<ItemStack> readOutputs(final NBTTagCompound comp) {
        if (!comp.hasKey("outputs")) {
            return null;
        }

        final NBTTagList outputList = comp.getTagList("outputs", 10);
        final List<ItemStack> output = new ArrayList<>();
        for (int z = 0; z < outputList.tagCount(); z++) {
            output.add(stackFromNBT(outputList.getCompoundTagAt(z)));
        }
        return output;
    }
}
