package com.just4usmp.settings.menu.gui;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;

public final class SettingsMenuHolder implements InventoryHolder {

    public enum PageType {
        MAIN,
        CATEGORY
    }

    private final PageType pageType;
    private final String categoryId;
    private Inventory inventory;

    public SettingsMenuHolder(PageType pageType, String categoryId) {
        this.pageType = pageType;
        this.categoryId = categoryId;
    }

    public PageType pageType() {
        return pageType;
    }

    public String categoryId() {
        return categoryId;
    }

    public void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }
}
