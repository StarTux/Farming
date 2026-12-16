package com.cavetale.farming.tree;

import com.cavetale.farming.tree.FruitTreeParts.Kind;
import com.cavetale.farming.tree.FruitTreeParts.Part;
import org.bukkit.block.Block;

record GrowthStep(Part parent, Block block, Kind kind, int remaining) { }
