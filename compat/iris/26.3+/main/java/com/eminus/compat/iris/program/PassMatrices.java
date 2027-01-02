package com.eminus.compat.iris.program;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.eminus.gpu.Std140;

import io.github.douira.glsl_transformer.ast.node.TranslationUnit;
import io.github.douira.glsl_transformer.ast.node.declaration.DeclarationMember;
import io.github.douira.glsl_transformer.ast.node.declaration.TypeAndInitDeclaration;
import io.github.douira.glsl_transformer.ast.node.expression.ReferenceExpression;
import io.github.douira.glsl_transformer.ast.node.type.qualifier.StorageQualifier;
import io.github.douira.glsl_transformer.ast.print.ASTPrinter;
import io.github.douira.glsl_transformer.ast.print.PrintType;
import io.github.douira.glsl_transformer.ast.query.Root;
import io.github.douira.glsl_transformer.ast.transform.ASTInjectionPoint;
import io.github.douira.glsl_transformer.ast.transform.JobParameters;
import io.github.douira.glsl_transformer.ast.transform.SingleASTTransformer;

import net.irisshaders.iris.pipeline.transform.PatchShaderType;

final class PassMatrices {
    static final Std140.Block BLOCK = Std140.block("EminusPass");
    static final Std140.Member MODEL_VIEW = BLOCK.add(Std140.Type.MAT4, "eminus_PassModelView");
    static final Std140.Member MODEL_VIEW_INVERSE = BLOCK.add(Std140.Type.MAT4, "eminus_PassModelViewInverse");
    static final Std140.Member PROJECTION = BLOCK.add(Std140.Type.MAT4, "eminus_PassProjection");
    static final Std140.Member PROJECTION_INVERSE = BLOCK.add(Std140.Type.MAT4, "eminus_PassProjectionInverse");
    static final Std140.Member NORMAL = BLOCK.add(Std140.Type.MAT4, "eminus_PassNormal");
    static final int SIZE_BYTES = BLOCK.sealSizeBytes();

    private static final Map<String, Std140.Member> RENAMED = Map.of(PackLink.MODEL_VIEW, MODEL_VIEW,
            PackLink.MODEL_VIEW_INVERSE, MODEL_VIEW_INVERSE, PackLink.PROJECTION, PROJECTION,
            PackLink.PROJECTION_INVERSE, PROJECTION_INVERSE);
    private static final String NORMAL_READ = "mat3(" + NORMAL.getName() + ")";
    private static final String DECLARATION = "layout(std140) uniform " + BLOCK.getName() + " {"
            + BLOCK.getMembers().stream().map(member -> member.getType().getGlsl() + " " + member.getName() + ";")
                    .collect(Collectors.joining(" "))
            + "};";

    private PassMatrices() {
    }

    static Map<PatchShaderType, String> moveIntoBlock(Map<PatchShaderType, String> stages) {
        SingleASTTransformer<JobParameters> parser = new SingleASTTransformer<>();
        Map<PatchShaderType, String> moved = new EnumMap<>(PatchShaderType.class);
        stages.forEach((stage, source) -> moved.put(stage, moveIntoBlock(parser, source)));
        return moved;
    }

    private static String moveIntoBlock(SingleASTTransformer<JobParameters> parser, String source) {
        TranslationUnit tree = parser.parseSeparateTranslationUnit(source);
        Root root = tree.getRoot();
        boolean isDeclared = dropDeclarations(root);
        boolean isRead = false;
        for (Map.Entry<String, Std140.Member> renamed : RENAMED.entrySet()) {
            isRead |= root.rename(renamed.getKey(), renamed.getValue().getName());
        }
        for (ReferenceExpression normal : root.identifierIndex.getReferenceExpressions(PackLink.NORMAL_MATRIX)
                .toList()) {
            normal.replaceByAndDelete(parser.parseExpression(root, NORMAL_READ));
            isRead = true;
        }
        if (!isDeclared && !isRead) {
            return source;
        }

        tree.parseAndInjectNode(parser, ASTInjectionPoint.BEFORE_DECLARATIONS, DECLARATION);
        return ASTPrinter.print(PrintType.INDENTED, tree);
    }

    private static boolean dropDeclarations(Root root) {
        boolean isDropped = false;
        for (TypeAndInitDeclaration declaration : root.nodeIndex.getStream(TypeAndInitDeclaration.class).toList()) {
            if (isUniform(declaration) && dropMembers(declaration)) {
                isDropped = true;
                if (declaration.getMembers().isEmpty()) {
                    declaration.getParent().detachAndDelete();
                }
            }
        }
        return isDropped;
    }

    private static boolean dropMembers(TypeAndInitDeclaration declaration) {
        boolean isDropped = false;
        for (DeclarationMember member : List.copyOf(declaration.getMembers())) {
            String name = member.getName().getName();
            if (RENAMED.containsKey(name) || name.equals(PackLink.NORMAL_MATRIX)) {
                member.detachAndDelete();
                isDropped = true;
            }
        }
        return isDropped;
    }

    private static boolean isUniform(TypeAndInitDeclaration declaration) {
        return declaration.getType().getTypeQualifier() != null && declaration.getType().getTypeQualifier()
                .getParts().stream().anyMatch(part -> part instanceof StorageQualifier storage
                        && storage.storageType == StorageQualifier.StorageType.UNIFORM);
    }
}
