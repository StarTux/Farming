package com.cavetale.farming.stats;

import com.winthier.sql.SQLRow;
import com.winthier.sql.SQLRow.Name;
import com.winthier.sql.SQLRow.NotNull;
import java.util.Date;
import java.util.UUID;
import lombok.Data;

/** One plant, from its seed to its end. SQLStatsStore writes the columns by name. */
@Data
@NotNull
@Name("plants")
public final class SQLPlant implements SQLRow {
    @Id private Integer id;
    @Unique private UUID plantId;
    @Keyed private UUID planter;
    @VarChar(40) private String server;
    /** The Mytems ID of the harvest item, like the block marker. */
    @VarChar(40) @Keyed private String plant;
    @VarChar(40) private String climate;
    @VarChar(40) @Nullable private String season;
    @Keyed private Date planted;
    @Default("0") private boolean test;
    @Nullable private Date firstRipe;
    @Nullable private Date firstHarvest;
    @Nullable private Date lastHarvest;
    @Default("0") private int harvests;
    @Default("0") private int items;
    @Default("0") private int itemsByOthers;
    @Default("0") private int timesDry;
    @Default("0") private int pestsCaught;
    @Default("0") private int pestsTreated;
    @Default("0") private int lostToPests;
    @Default("0") private int lostToSeason;
    @Nullable private Date ended;
    @VarChar(40) @Nullable private String endReason;

    public SQLPlant() { }
}
