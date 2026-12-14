package vn.hrmpig.asset.internal.entity;

import java.time.LocalDate;

/**
 * The details of an asset HR may edit.
 *
 * @param name display name
 * @param serial manufacturer serial number, or null
 * @param value purchase value in VND, or null
 * @param purchaseDate purchase date, or null
 * @param supplier supplier, or null
 * @param note free note, or null
 */
public record AssetDetails(
    String name, String serial, Long value, LocalDate purchaseDate, String supplier, String note) {}
