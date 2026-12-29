package com.trtr.module;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记一个内容模块。带此注解的类必须有 {@code public static void init(IEventBus modBus)}，
 * 模组构造时按类名顺序自动调用（见 {@link Modules}）。
 *
 * 模块在自己的类里用共享的 DeferredRegister（TRTRItems.ITEMS、TRTRBlocks.BLOCKS、
 * TRTRBlockEntities.TYPES、TRTRComponents.COMPONENTS 等）登记内容，并通过各扩展点
 * （RockHardness、KilnRecipes、Compositions、Crucible）接入已有系统，不需要改动公共文件。
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Module {
}
