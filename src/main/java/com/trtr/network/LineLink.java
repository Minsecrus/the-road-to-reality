package com.trtr.network;

/** 自己有电阻的连接：两根电杆之间的一档线。没有这个接口的连接不损耗。 */
public interface LineLink {
    double resistanceOhm();

    /** 这一秒流过它的电流，A。没有电流流过就不调用。 */
    void carried(double amperes);
}
