import org.gradle.api.file.FileTreeElement
import org.gradle.api.specs.Spec

class ExcludeGeneratedSourcesSpec : Spec<FileTreeElement> {
    override fun isSatisfiedBy(element: FileTreeElement): Boolean {
        val path = element.file.invariantSeparatorsPath
        return path.contains("/build/") || path.contains("/generated/")
    }
}
