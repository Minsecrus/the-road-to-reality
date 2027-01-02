package com.trtr.steel;

import com.trtr.chem.Mixture;
import com.trtr.process.Refining;

/**
 * 炉子里有一池钢水（或者生铁水）的设备：搅炼炉、转炉、平炉、坩埚钢炉、电弧炉。界面、记录、取样都来这里问，
 * 读数由成分算（{@link Refining#read}），不另存。
 */
public interface SteelBath {
    /** 池子里的东西，金属连着渣。 */
    Mixture bath();

    double bathK();

    /** 化平了没有；没化平的舀不出样，也看不出冒什么泡。 */
    boolean fluid();

    default Refining.Reading reading() {
        Refining.Reading read = Refining.read(bath(), bathK());
        return fluid() || read.look() == Refining.Look.PASTY ? read : new Refining.Reading(Refining.Look.PASTY, read.carbon(), read.silicon(), read.manganese(), read.phosphorus(),
                read.sulfur(), read.chromium(), read.slag(), read.slagShare(), read.lime(), read.ironOxide());
    }
}
