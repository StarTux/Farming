package com.cavetale.farming.stats;

import com.winthier.sql.SQLRow;
import com.winthier.sql.SQLRow.Name;
import com.winthier.sql.SQLRow.NotNull;
import com.winthier.sql.SQLRow.UniqueKey;
import java.util.UUID;
import lombok.Data;

/** One player on one farming day, on all servers together. */
@Data
@NotNull
@Name("player_days")
@UniqueKey({"player", "day"})
public final class SQLPlayerDay implements SQLRow {
    @Id private Integer id;
    private UUID player;
    /** ISO date. A text stays the same in every time zone. */
    @VarChar(10) @Keyed private String day;
    @Default("0") private int minutes;
    @Default("0") private int planted;
    @Default("0") private int watered;
    @Default("0") private int harvests;
    @Default("0") private int treatments;

    public SQLPlayerDay() { }
}
