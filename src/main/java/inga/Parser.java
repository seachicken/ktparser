package inga;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.util.Disposer;
import com.intellij.openapi.util.text.StringUtil;
import inga.model.*;
import org.jetbrains.kotlin.cli.jvm.compiler.EnvironmentConfigFiles;
import org.jetbrains.kotlin.cli.jvm.compiler.KotlinCoreEnvironment;
import org.jetbrains.kotlin.config.CompilerConfiguration;
import org.jetbrains.kotlin.psi.KtPsiFactory;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.stream.Stream;

public class Parser implements AutoCloseable {
    private final KtPsiFactory factory;
    private final Disposable disposable;

    public Parser() {
        var configuration = new CompilerConfiguration();
        disposable = Disposer.newDisposable();
        var environment = KotlinCoreEnvironment.createForProduction(disposable, configuration, EnvironmentConfigFiles.JVM_CONFIG_FILES);
        factory = new KtPsiFactory(environment.getProject(), false);
    }

    public PsiElement parse(Path path) {
        try {
            String text = Files.readString(path);
            if (text.startsWith("\uFEFF")) {
                text = text.substring(1);
            }
            // Source roots retain old PSI when a path is edited in a running parser.
            return parse(factory.createFile(path.getFileName().toString(), StringUtil.convertLineSeparators(text)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private PsiElement parse(com.intellij.psi.PsiElement element) {
        if (element instanceof org.jetbrains.kotlin.psi.KtFile file) {
            return new KtFile(
                    element.getNode().getElementType().toString(),
                    element.getTextOffset(),
                    element.getTextRange(),
                    Arrays.stream(element.getChildren()).map(this::parse).toList(),
                    file.getPackageFqName().asString());
        } else if (element instanceof org.jetbrains.kotlin.psi.KtImportDirective importDirective) {
            return new KtImportDirective(
                    element.getNode().getElementType().toString(),
                    element.getTextOffset(),
                    element.getTextRange(),
                    Arrays.stream(element.getChildren()).map(this::parse).toList(),
                    importDirective.getImportPath() == null ? null : importDirective.getImportPath().toString());
        } else if (element instanceof org.jetbrains.kotlin.psi.KtModifierList modifiers) {
            return new PsiElement(
                    element.getNode().getElementType().toString(),
                    element.getTextOffset(),
                    element.getTextRange(),
                    // visibility modifiers cannot be obtained with getChildren()
                    (modifiers.getChildren().length == 0
                            ? Stream.of(modifiers.getFirstChild())
                            : Arrays.stream(modifiers.getChildren())).map(this::parse).toList());
        } else if (element instanceof org.jetbrains.kotlin.psi.KtClass clazz) {
            return new KtNameReferenceExpression(
                    element.getNode().getElementType().toString(),
                    element.getTextOffset(),
                    element.getTextRange(),
                    Arrays.stream(element.getChildren()).map(this::parse).toList(),
                    clazz.getName());
        } else if (element instanceof org.jetbrains.kotlin.psi.KtParameter parameter) {
            // TODO: make it common in the structure
            return new KtNameReferenceExpression(
                    element.getNode().getElementType().toString(),
                    element.getTextOffset(),
                    element.getTextRange(),
                    Arrays.stream(element.getChildren()).map(this::parse).toList(),
                    parameter.getName());
        } else if (element instanceof org.jetbrains.kotlin.psi.KtProperty property) {
            return new KtProperty(
                    element.getNode().getElementType().toString(),
                    element.getTextOffset(),
                    element.getTextRange(),
                    Arrays.stream(element.getChildren()).map(this::parse).toList(),
                    property.getName(),
                    property.getFqName() == null ? null : property.getFqName().asString());
        } else if (element instanceof org.jetbrains.kotlin.psi.KtNamedFunction namedFunction) {
            return new KtNamedFunction(
                    element.getNode().getElementType().toString(),
                    element.getTextOffset(),
                    element.getTextRange(),
                    Arrays.stream(element.getChildren()).map(this::parse).toList(),
                    namedFunction.getName(),
                    namedFunction.getFqName() == null ? null : namedFunction.getFqName().asString());
        } else if (element instanceof org.jetbrains.kotlin.psi.KtNameReferenceExpression nameReferenceExpression) {
            return new KtNameReferenceExpression(
                    element.getNode().getElementType().toString(),
                    element.getTextOffset(),
                    element.getTextRange(),
                    Arrays.stream(element.getChildren()).map(this::parse).toList(),
                    nameReferenceExpression.getReferencedName());
        } else if (element instanceof org.jetbrains.kotlin.psi.KtLiteralStringTemplateEntry entry) {
            return new KtNameReferenceExpression(
                    element.getNode().getElementType().toString(),
                    element.getTextOffset(),
                    element.getTextRange(),
                    Arrays.stream(element.getChildren()).map(this::parse).toList(),
                    entry.getText());
        } else {
            return new PsiElement(
                    element.getNode().getElementType().toString(),
                    element.getTextOffset(),
                    element.getTextRange(),
                    Arrays.stream(element.getChildren()).map(this::parse).toList());
        }
    }

    @Override
    public void close() {
        disposable.dispose();
    }
}
