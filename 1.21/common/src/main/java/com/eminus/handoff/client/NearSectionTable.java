package com.eminus.handoff.client;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import com.eminus.cell.CellFrame;
import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;
import com.eminus.compat.sodium.SodiumDrawnSections;
import com.eminus.compat.sodium.SodiumMixinPlugin;
import com.eminus.frame.client.GameFrames;
import com.eminus.gpu.Format;
import com.eminus.gpu.Gpu;
import com.eminus.gpu.buffer.Buffer;
import com.eminus.gpu.buffer.BufferUsage;
import com.eminus.gpu.buffer.TexelView;
import com.eminus.handoff.NearSections;
import com.eminus.mesh.output.MeshSummary;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;

import org.jspecify.annotations.Nullable;

public final class NearSectionTable implements AutoCloseable {
    public static final Format TEXEL_FORMAT = Format.R32_UINT;

    private static final String LABEL = "eminus-near-sections";
    private static final String UNOWNED_LABEL = "eminus-unowned-near-sections";
    private static final Set<BufferUsage> USAGE = EnumSet.of(BufferUsage.TEXEL, BufferUsage.COPY_DST);
    private static final long START_OF_BUFFER = 0L;

    private final Gpu gpu;
    private final String label;
    private final NearSections sections = new NearSections();
    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
    private final NearSections.SectionQuery query = this::isOwned;
    private final boolean isSodiumPresent = SodiumMixinPlugin.isSodiumPresent();
    private final LongOpenHashSet drawn = new LongOpenHashSet();

    private Buffer buffer;
    private TexelView view;
    private ByteBuffer scratch;
    private IntBuffer texels;
    private @Nullable LevelRenderer levelRenderer;

    private NearSectionTable(Gpu gpu, String label) {
        this.gpu = gpu;
        this.label = label;
        allocate(Integer.BYTES);
    }

    public static NearSectionTable create(Gpu gpu) {
        gpu.assertRenderThread();
        return new NearSectionTable(gpu, LABEL);
    }

    public static NearSectionTable createUnowned(Gpu gpu) {
        gpu.assertRenderThread();
        return new NearSectionTable(gpu, UNOWNED_LABEL);
    }

    public NearSections getSections() {
        return sections;
    }

    public TexelView getTexels() {
        return view;
    }

    public void fill(LevelRenderer renderer, List<MeshSummary> meshes, CellFrame frame, int cameraSectionX,
            int cameraSectionZ, int radiusSections, int minSectionY, int sectionCount) {
        gpu.assertRenderThread();
        levelRenderer = renderer;
        if (!isSodiumPresent) {
            GameFrames.visibleSections(renderer, drawn);
        }

        sections.reset(cameraSectionX, cameraSectionZ, radiusSections, minSectionY, sectionCount);
        queryMeshes(meshes, frame);
        levelRenderer = null;
        upload();
    }

    private void queryMeshes(List<MeshSummary> meshes, CellFrame frame) {
        for (MeshSummary mesh : meshes) {
            long key = mesh.key();
            int sideSections = DetailLevel.blocksPerCell(CellKey.level(key));
            int minX = CellFrame.originXOf(key);
            int minY = frame.originYOf(key);
            int minZ = CellFrame.originZOf(key);
            sections.queryBlocks(minX, minY, minZ, minX + sideSections, minY + sideSections, minZ + sideSections, query);
        }
    }

    @Override
    public void close() {
        free();
    }

    private boolean isOwned(int sectionX, int sectionY, int sectionZ) {
        pos.set(sectionX * NearSections.SECTION_BLOCKS, sectionY * NearSections.SECTION_BLOCKS,
                sectionZ * NearSections.SECTION_BLOCKS);
        LevelRenderer renderer = Objects.requireNonNull(levelRenderer, "sections are queried inside fill");
        if (isSodiumPresent) {
            return GameFrames.isSectionCompiled(renderer, pos)
                    && SodiumDrawnSections.isDrawn(sectionX, sectionY, sectionZ);
        }

        return drawn.contains(SectionPos.asLong(sectionX, sectionY, sectionZ))
                && GameFrames.isGridSectionDrawable(renderer, pos);
    }

    private void upload() {
        int bytes = sections.getTexelCount() * Integer.BYTES;
        if (buffer.getSizeBytes() < bytes) {
            free();
            allocate(bytes);
        }

        texels.clear();
        texels.put(sections.getOwned(), 0, sections.getTexelCount());
        gpu.write(buffer, START_OF_BUFFER, scratch.clear().limit(bytes));
    }

    private void allocate(int bytes) {
        buffer = gpu.buffer(label, USAGE, bytes);
        view = gpu.texelView(buffer, TEXEL_FORMAT);
        scratch = ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder());
        texels = scratch.asIntBuffer();
    }

    private void free() {
        view.close();
        buffer.close();
    }
}
