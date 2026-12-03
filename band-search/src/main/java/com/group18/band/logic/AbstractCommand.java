package com.group18.band.logic;

/**
 * 所有指令的抽象父類別（Command Pattern）。負責人：A
 *
 * @param <T> 執行結果型別
 */
public abstract class AbstractCommand<T> {

    public abstract T execute();
}
