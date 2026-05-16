package im.com.wellmodificator;

final class ModifierStatus {

    private final boolean active;
    private final boolean forever;
    private final long expiresAt;

    private ModifierStatus(boolean active, boolean forever, long expiresAt) {
        this.active = active;
        this.forever = forever;
        this.expiresAt = expiresAt;
    }

    static ModifierStatus inactive() {
        return new ModifierStatus(false, false, 0L);
    }

    static ModifierStatus until(long expiresAt) {
        return new ModifierStatus(true, false, expiresAt);
    }

    static ModifierStatus forever() {
        return new ModifierStatus(true, true, ModifierDefinition.FOREVER);
    }

    boolean isActive() {
        return this.active;
    }

    boolean isForever() {
        return this.forever;
    }

    String formatRemaining() {
        if (!this.active) {
            return TimeUtil.formatRemaining(0L);
        }
        if (this.forever) {
            return TimeUtil.formatRemaining(ModifierDefinition.FOREVER);
        }
        return TimeUtil.formatRemaining(this.expiresAt - System.currentTimeMillis());
    }
}
