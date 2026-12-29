package com.bgsoftware.superiorskyblock.api.config;

public final class SettingsManager {
    public CategoriesMapper getBlockCategoriesMapping() { return new CategoriesMapper(); }

    public static final class CategoriesMapper {
        public com.bgsoftware.superiorskyblock.api.key.KeyCategory getCategoryByName(String name) {
            return "ALL".equals(name) ? new com.bgsoftware.superiorskyblock.api.key.KeyCategory(name) : null;
        }
        public java.util.List<com.bgsoftware.superiorskyblock.api.key.KeyCategory> getCategories(
                com.bgsoftware.superiorskyblock.api.key.Key key) {
            return java.util.List.of(new com.bgsoftware.superiorskyblock.api.key.KeyCategory("ALL"));
        }
    }
}
