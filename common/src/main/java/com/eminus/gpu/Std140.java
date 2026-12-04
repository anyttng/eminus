package com.eminus.gpu;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

import org.joml.Matrix4fc;
import org.joml.Vector4fc;

public final class Std140 {
    private static final int SCALAR_BYTES = 4;
    private static final int VECTOR_BYTES = 16;
    private static final int VEC3_BYTES = 12;
    private static final int MAT4_BYTES = 64;
    private static final int MAX_MEMBERS = Long.SIZE;

    private Std140() {
    }

    public static Block block(String name) {
        return new Block(name);
    }

    private static int aligned(int offsetBytes, int alignmentBytes) {
        return (offsetBytes + alignmentBytes - 1) & -alignmentBytes;
    }

    public enum Type {
        FLOAT("float", SCALAR_BYTES, SCALAR_BYTES),
        INT("int", SCALAR_BYTES, SCALAR_BYTES),
        IVEC3("ivec3", VECTOR_BYTES, VEC3_BYTES),
        VEC3("vec3", VECTOR_BYTES, VEC3_BYTES),
        VEC4("vec4", VECTOR_BYTES, VECTOR_BYTES),
        MAT4("mat4", VECTOR_BYTES, MAT4_BYTES);

        private final String glsl;
        private final int alignmentBytes;
        private final int bytes;

        Type(String glsl, int alignmentBytes, int bytes) {
            this.glsl = glsl;
            this.alignmentBytes = alignmentBytes;
            this.bytes = bytes;
        }

        public String getGlsl() {
            return glsl;
        }
    }

    public static final class Member {
        private final Block block;
        private final int index;
        private final String name;
        private final Type type;
        private final int offsetBytes;

        private Member(Block block, int index, String name, Type type, int offsetBytes) {
            this.block = block;
            this.index = index;
            this.name = name;
            this.type = type;
            this.offsetBytes = offsetBytes;
        }

        public String getName() {
            return name;
        }

        public Type getType() {
            return type;
        }

        public int getOffsetBytes() {
            return offsetBytes;
        }
    }

    public static final class Block {
        private final String name;
        private final List<Member> members = new ArrayList<>();
        private int sizeBytes;
        private boolean isSealed;

        private Block(String name) {
            this.name = name;
        }

        public Member add(Type type, String memberName) {
            if (isSealed) {
                throw new IllegalStateException("Uniform block " + name + " was sized before " + memberName
                        + " was added");
            }
            if (members.size() == MAX_MEMBERS) {
                throw new IllegalStateException("Uniform block " + name + " holds more than " + MAX_MEMBERS
                        + " members");
            }

            int offset = aligned(sizeBytes, type.alignmentBytes);
            Member member = new Member(this, members.size(), memberName, type, offset);
            members.add(member);
            sizeBytes = offset + type.bytes;
            return member;
        }

        public String getName() {
            return name;
        }

        public List<Member> getMembers() {
            return List.copyOf(members);
        }

        public int sealSizeBytes() {
            isSealed = true;
            return sizeBytes;
        }

        public Writer into(ByteBuffer buffer) {
            return new Writer(this, buffer);
        }

        private long allWritten() {
            return members.size() == MAX_MEMBERS ? -1L : (1L << members.size()) - 1;
        }
    }

    public static final class Writer {
        private final Block block;
        private final ByteBuffer buffer;
        private final int start;
        private long written;

        private Writer(Block block, ByteBuffer buffer) {
            this.block = block;
            this.buffer = buffer;
            this.start = buffer.position();
        }

        public Writer putFloat(Member member, float value) {
            buffer.putFloat(at(member, Type.FLOAT), value);
            return this;
        }

        public Writer putInt(Member member, int value) {
            buffer.putInt(at(member, Type.INT), value);
            return this;
        }

        public Writer putIVec3(Member member, int x, int y, int z) {
            int at = at(member, Type.IVEC3);
            buffer.putInt(at, x).putInt(at + SCALAR_BYTES, y).putInt(at + 2 * SCALAR_BYTES, z);
            return this;
        }

        public Writer putVec3(Member member, float x, float y, float z) {
            int at = at(member, Type.VEC3);
            buffer.putFloat(at, x).putFloat(at + SCALAR_BYTES, y).putFloat(at + 2 * SCALAR_BYTES, z);
            return this;
        }

        public Writer putVec4(Member member, Vector4fc value) {
            value.get(at(member, Type.VEC4), buffer);
            return this;
        }

        public Writer putMat4(Member member, Matrix4fc value) {
            value.get(at(member, Type.MAT4), buffer);
            return this;
        }

        public ByteBuffer get() {
            if (written != block.allWritten()) {
                throw new IllegalStateException("Uniform block " + block.name + " was handed over with a member"
                        + " left unwritten");
            }
            return buffer.limit(start + block.sealSizeBytes()).position(start);
        }

        private int at(Member member, Type type) {
            if (member.block != block || member.type != type) {
                throw new IllegalArgumentException(member.name + " is not a " + type.glsl + " of uniform block "
                        + block.name);
            }
            written |= 1L << member.index;
            return start + member.offsetBytes;
        }
    }
}
