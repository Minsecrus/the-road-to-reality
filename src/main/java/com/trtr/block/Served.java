package com.trtr.block;

/** 做好了一件摆在外面、看得见的设备：来取活的机械手靠夹具上的开关知道有没有东西，不会把正切着的料拔出来。 */
public interface Served {
    /** 此刻空手去取，取得到做好的东西。 */
    boolean ready();
}
