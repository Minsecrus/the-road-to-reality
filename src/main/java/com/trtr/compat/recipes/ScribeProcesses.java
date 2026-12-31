package com.trtr.compat.recipes;

import java.util.List;

import com.trtr.process.ScribeRules;

/** 抄书（docs/048）：一条，说清料、书架和门槛；哪本书凭哪件事，在讲台的界面和 wiki 里。 */
public final class ScribeProcesses {
    public static List<ProcessEntry> all() {
        return List.of(ProcessEntry.of(ProcessCategory.SCRIBE, "enchanted_book")
                .in("minecraft:paper", ScribeRules.SHEETS_PER_LEVEL)
                .in(Slot.of(StackRef.of("trtr:ink_stick", ScribeRules.INK_PER_LEVEL), StackRef.of("minecraft:ink_sac", ScribeRules.INK_PER_LEVEL)))
                .in(Slot.of(StackRef.of("minecraft:leather", ScribeRules.BINDING), StackRef.of("trtr:tanned_leather", ScribeRules.BINDING),
                        StackRef.of("trtr:tawed_leather", ScribeRules.BINDING)))
                .out("minecraft:enchanted_book", 1)
                .cond("scribe_level")
                .cond("scribe_shelves", Arg.num(ScribeRules.REACH), Arg.num(ScribeRules.FULL_LIBRARY))
                .cond("scribe_deed").build());
    }

    private ScribeProcesses() {}
}
