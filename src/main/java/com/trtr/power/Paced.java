package com.trtr.power;

/** 自己定转速的动力源（蒸汽机、内燃机）：没装调速器时转速跟着负荷漂，带着的交流发电机频率也跟着漂。 */
public interface Paced {
    /** 转速对额定的比例；停着是 0。装了调速器就是 1。 */
    double pace();
}
