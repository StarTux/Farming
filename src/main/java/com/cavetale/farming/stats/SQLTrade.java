package com.cavetale.farming.stats;

import com.winthier.sql.SQLRow;
import com.winthier.sql.SQLRow.Name;
import com.winthier.sql.SQLRow.NotNull;
import java.util.Date;
import java.util.UUID;
import lombok.Data;

/** One trade. See Trade. */
@Data
@NotNull
@Name("trades")
public final class SQLTrade implements SQLRow {
    @Id private Integer id;
    @Keyed private Date time;
    @VarChar(40) private String server;
    @Keyed @Nullable private UUID player;
    @VarChar(40) private String kind;
    @VarChar(40) @Keyed private String item;
    private int amount;
    private int rubies;
    private double coins;

    public SQLTrade() { }
}
