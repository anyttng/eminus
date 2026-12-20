package com.eminus.client.gpu.opengl;

import java.util.function.IntConsumer;

final class OpenGlName {
    private final int id;
    private final IntConsumer delete;
    private boolean isDeleted;

    OpenGlName(int id, IntConsumer delete) {
        this.id = id;
        this.delete = delete;
    }

    int getId() {
        return id;
    }

    void delete() {
        if (isDeleted) {
            return;
        }

        isDeleted = true;
        delete.accept(id);
    }
}
