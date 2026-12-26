package io.github.gtnhshell.kernel.transfer;

/**
 * 颜色冲突时可选的仓及其颜色，用于告诉调用方该把 {@code toColor} 或仓键改成什么。
 *
 * @param hatch 仓的稳定 id，形如 h-8f3a
 * @param color 仓的规范颜色名；认不出来时为 unknown
 */
public record HatchColor(String hatch, String color) {}
