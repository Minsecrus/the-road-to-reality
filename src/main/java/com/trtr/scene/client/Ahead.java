package com.trtr.scene.client;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

import com.mojang.logging.LogUtils;
import net.minecraft.Util;
import org.slf4j.Logger;

/**
 * 放到后台去推的一次试算：推得久的（一柱石灰岩、一池钢水）不让画面等。问的东西变了就重推一遍，没推完之前还给上一回的。
 * 交给它的那份工作只许碰抄出来的状态，和它自己专用的试算对象。
 */
final class Ahead<R> {
    private static final Logger LOGGER = LogUtils.getLogger();

    private CompletableFuture<R> running;
    private Object asked;
    private R last;

    Ahead(R before) {
        last = before;
    }

    /** key 变了才重推；相等看 equals，状态那种就是看是不是同一份。 */
    R ask(Object key, Supplier<R> work) {
        if (running != null && running.isDone()) {
            try {
                last = running.join();
            } catch (RuntimeException broken) {
                LOGGER.error("A trial failed", broken);
            }
            running = null;
        }
        if (running == null && !Objects.equals(asked, key)) {
            asked = key;
            running = CompletableFuture.supplyAsync(work, Util.backgroundExecutor());
        }
        return last;
    }
}
