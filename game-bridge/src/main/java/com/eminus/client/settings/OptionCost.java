package com.eminus.client.settings;

import org.jspecify.annotations.Nullable;

public enum OptionCost {
    LOD_QUALITY(Restart.LOD_QUALITY, null),
    LOD_DISTANCE(Restart.RESIZE, null),
    DETAIL_DISTANCE(Restart.RESIZE, null),
    SHADER_PACK_LOD(Restart.RELOAD_PACK, null),
    LOD_ANIMATIONS(Restart.RELOAD_PACK, SettingImpact.MEDIUM),
    LOD_SHADOWS(null, SettingImpact.HIGH),
    VOXEL_SIZE(Restart.REREAD, SettingImpact.HIGH),
    TEXTURES(Restart.RETEXTURE, SettingImpact.LOW),
    BLOCK_SHAPES(Restart.REBUILD, SettingImpact.LOW),
    LEAVES(Restart.REBUILD, SettingImpact.MEDIUM),
    GRASS_AND_FLOWERS(Restart.REBUILD, SettingImpact.LOW),
    CORNER_OCCLUSION(Restart.REBUILD, SettingImpact.MEDIUM);

    public enum Restart {
        REBUILD("rebuild"),
        RESIZE("resize"),
        RETEXTURE("retexture"),
        REREAD("reread"),
        LOD_QUALITY("lod_quality"),
        RELOAD_PACK("reload_pack");

        private final String key;

        Restart(String key) {
            this.key = key;
        }

        public String getKey() {
            return key;
        }
    }

    private final @Nullable Restart restart;
    private final @Nullable SettingImpact impact;

    OptionCost(@Nullable Restart restart, @Nullable SettingImpact impact) {
        this.restart = restart;
        this.impact = impact;
    }

    public @Nullable Restart getRestart() {
        return restart;
    }

    public @Nullable SettingImpact getImpact() {
        return impact;
    }
}
