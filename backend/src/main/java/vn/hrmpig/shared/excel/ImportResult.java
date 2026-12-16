package vn.hrmpig.shared.excel;

/**
 * Outcome of an all-or-nothing import that was accepted.
 *
 * @param imported rows written
 */
public record ImportResult(int imported) {}
