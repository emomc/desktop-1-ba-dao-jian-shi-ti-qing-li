package com.sbclean;

/** 尸体的分类。 */
public enum StandKind {
    /** 玩家或怪物死亡后，刀掉落生成的“尸体”（刀挂台）。 */
    DEATH_DROP,
    /** 其它来源（玩家手动放置的刀挂台、插件安装前就存在的、或无法判定的）。 */
    PLACED
}
