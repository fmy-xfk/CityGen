package cn.myfrank.citygen.gui;

@FunctionalInterface
public interface EventHandler<T extends EventArgs> {
    void handle(Object sender, T e);
}