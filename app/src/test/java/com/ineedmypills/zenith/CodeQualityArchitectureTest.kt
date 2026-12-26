package com.ineedmypills.zenith

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import com.lemonappdev.konsist.api.verify.assertTrue
import org.junit.Test

class CodeQualityArchitectureTest {
    @Test
    fun `no production file resides in or imports util or utils package`() {
        productionFiles().assertTrue { file ->
            val pkg = file.packagee?.name.orEmpty()
            val isUtilPkg = pkg.split(".").any { it == "util" || it == "utils" }
            val hasUtilImport =
                file.imports.any { import ->
                    val name = import.name
                    name.startsWith("com.ineedmypills.zenith") &&
                        name.split(".").any { it == "util" || it == "utils" }
                }
            !isUtilPkg && !hasUtilImport
        }
    }

    @Test
    fun `interfaces must not have I prefix`() {
        Konsist
            .scopeFromProject()
            .interfaces()
            .filter { !it.containingFile.path.contains("test") && !it.containingFile.path.contains("build") }
            .assertTrue {
                !it.name.matches(Regex("^I[A-Z].*"))
            }
    }

    @Test
    fun `mvi and component classes naming conventions`() {
        Konsist
            .scopeFromProject()
            .classes(includeNested = false)
            .filter { it.resideInPackage("..store..") || it.resideInPackage("..component..") }
            .assertTrue { cls ->
                cls.name.endsWith("Store") ||
                    cls.name.endsWith("StoreFactory") ||
                    cls.name.endsWith("Component") ||
                    cls.name.endsWith("ComponentImpl") ||
                    cls.name.endsWith("StoreImpl") ||
                    cls.name.endsWith("Executor") ||
                    cls.name.endsWith("ExecutorImpl") ||
                    cls.name.endsWith("ReducerImpl") ||
                    cls.name.endsWith("Handler") ||
                    cls.name.endsWith("Loader") ||
                    cls.name.endsWith("Delegate") ||
                    cls.name.endsWith("Deps") ||
                    cls.name.endsWith("Dependencies") ||
                    cls.name.endsWith("Callbacks") ||
                    cls.name.endsWith("Target") ||
                    cls.name.contains("Test") ||
                    cls.name.contains("State") ||
                    cls.name.contains("Intent") ||
                    cls.name.contains("Label") ||
                    cls.name.contains("Message") ||
                    cls.name.contains("Action") ||
                    cls.name.contains("Config") ||
                    cls.name.contains("Factory") ||
                    cls.name.contains("Url") ||
                    cls.name.contains("Status")
            }
    }

    @Test
    fun `no kotlin reflect imports allowed in production code`() {
        productionFiles().assertTrue { file ->
            file.imports.none { import ->
                import.name.startsWith("kotlin.reflect")
            }
        }
    }

    @Test
    fun `no java reflect imports allowed in production code`() {
        productionFiles().assertTrue { file ->
            file.imports.none { import ->
                import.name.startsWith("java.lang.reflect")
            }
        }
    }

    @Test
    fun `no reflection API usage patterns in production code`() {
        val reflectionPatterns =
            listOf(
                "::class.java.methods",
                "::class.java.fields",
                "::class.java.declaredMethods",
                "::class.java.declaredFields",
                "::class.java.constructors",
                "::class.java.declaredConstructors",
                ".javaClass.methods",
                ".javaClass.fields",
                ".javaClass.declaredMethods",
                ".javaClass.declaredFields",
                ".memberProperties",
                ".memberFunctions",
                ".memberExtensionProperties",
                ".memberExtensionFunctions",
                ".declaredMemberProperties",
                ".declaredMemberFunctions",
                "Class.forName(",
            )

        productionFiles().assertTrue { file ->
            val text = file.text
            reflectionPatterns.none { pattern -> text.contains(pattern) }
        }
    }

    @Test
    fun `every test function contains at least one assertion`() {
        val assertionPatterns =
            listOf(
                "assert(",
                "assertEquals(",
                "assertTrue(",
                "assertFalse(",
                "assertNotNull(",
                "assertNull(",
                "assertThrows(",
                "assertThrows<",
                "assertFailsWith(",
                "assertFailsWith<",
                "assertIs(",
                "assertIs<",
                "assertContains(",
                "assertThat(",
                "shouldBe ",
                "shouldNot",
                "shouldThrow",
                "verify(",
                "verify {",
                "verifySuspend(",
                "verifySuspend {",
                "coVerify(",
                "coVerify {",
                "confirmVerified(",
                "expectThat(",
                ".assertTrue",
                "awaitItem()",
                "expectMostRecentItem()",
            )

        val testFunctions =
            Konsist
                .scopeFromProject()
                .classes()
                .filter { classDecl ->
                    val pathSegments = classDecl.containingFile.path.split("/", "\\")
                    classDecl.annotations.none { it.name == "Ignore" } &&
                        pathSegments.none { it == "androidTest" }
                }.flatMap { it.functions() }
                .filter { function ->
                    function.annotations.any { it.name == "Test" } &&
                        function.annotations.none { it.name == "Ignore" }
                }

        testFunctions.assertTrue { function ->
            val bodyText = function.text
            assertionPatterns.any { pattern -> bodyText.contains(pattern) }
        }
    }

    @Test
    fun `store states have only val properties and immutable collections`() {
        Konsist
            .scopeFromProject()
            .classes()
            .filter {
                it.name == "State" && it.resideInPackage("..store..") && !it.containingFile.path.contains("test")
            }
            .assertTrue { stateClass ->
                val allPropertiesVal = stateClass.properties().none { it.isVar }
                val noUnstableCollections = stateClass.properties().none { prop ->
                    val typeName = prop.type?.name.orEmpty()
                    typeName.startsWith("List<") ||
                        typeName.startsWith("Map<") ||
                        typeName.startsWith("Set<") ||
                        typeName.startsWith("kotlin.collections.List") ||
                        typeName.startsWith("kotlin.collections.Map") ||
                        typeName.startsWith("kotlin.collections.Set")
                }
                allPropertiesVal && noUnstableCollections
            }
    }

    @Test
    fun `decompose component interfaces have no mutable properties or flows`() {
        Konsist
            .scopeFromProject()
            .interfaces()
            .filter { iface ->
                iface.name.endsWith("Component") && iface.resideInPackage("..component..") &&
                    !iface.containingFile.path.contains("test")
            }.assertTrue { compInterface ->
                compInterface.properties().none { prop ->
                    val typeName = prop.type?.name.orEmpty()
                    typeName.contains("MutableStateFlow") || typeName.contains("MutableSharedFlow")
                }
            }
    }

    @Test
    fun `usecase classes have single operator invoke function`() {
        Konsist
            .scopeFromProject()
            .classes()
            .filter { cls ->
                cls.name.endsWith("UseCase") && cls.resideInPackage("..usecase..") &&
                    !cls.containingFile.path.contains("test")
            }
            .assertTrue { useCase ->
                useCase.functions().any { it.hasOperatorModifier && it.name == "invoke" }
            }
    }

    @Test
    fun `no println or print calls allowed in production code`() {
        val printCallRegex = Regex("""(?<![A-Za-z0-9_.])(println|print)\s*\(""")
        productionFiles().assertTrue { file ->
            !printCallRegex.containsMatchIn(file.text)
        }
    }

    @Test
    fun `no detekt baseline files allowed in repository`() {
        val currentDir = java.io.File(System.getProperty("user.dir").orEmpty())
        val rootDir = currentDir.parentFile ?: currentDir
        val baselines =
            rootDir
                .walkTopDown()
                .onEnter { dir -> dir.name != "build" && dir.name != ".gradle" && dir.name != ".git" }
                .filter { it.isFile && it.name == "detekt-baseline.xml" }
                .map { it.relativeTo(rootDir).path }
                .toList()
        org.junit.Assert.assertTrue(
            "detekt-baseline.xml files are forbidden: $baselines",
            baselines.isEmpty(),
        )
    }

    @Test
    fun `no detekt or arbitrary suppressions allowed in production code`() {
        val allowedCompilerSuppressions =
            setOf(
                "DEPRECATION",
                "UNCHECKED_CAST",
            )
        val suppressRegex = Regex("""@(?:file:)?Suppress(?:Warnings)?\s*\(([^)]*)\)""")
        val stringLiteralRegex = Regex(""""([^"]+)"""")

        productionFiles().assertTrue { file ->
            file.text.lines().all { line ->
                if (line.contains("// human-approved-suppress:")) {
                    true
                } else {
                    suppressRegex.findAll(line).all { match ->
                        val args = stringLiteralRegex.findAll(match.groupValues[1]).map { it.groupValues[1] }.toList()
                        !match.value.startsWith("@file:") &&
                            !match.value.startsWith("@SuppressWarnings") &&
                            args.isNotEmpty() &&
                            args.all { it in allowedCompilerSuppressions }
                    }
                }
            }
        }
    }

    @Test
    fun `no deprecated annotations in production code during pre-release phase`() {
        productionFiles().assertTrue { file ->
            val text = file.text
            !text.contains("@Deprecated") && !text.contains("@java.lang.Deprecated")
        }
    }

    private companion object {
        private val TEST_SOURCE_SETS: Set<String> =
            setOf(
                "test",
                "androidTest",
                "androidHostTest",
                "commonTest",
                "jvmTest",
            )

        fun productionFiles(): List<KoFileDeclaration> =
            Konsist
                .scopeFromProject()
                .files
                .filter { file ->
                    val segments = file.path.split("/", "\\")
                    segments.none {
                        it in TEST_SOURCE_SETS || it == "build-logic" || it == "build" || it.startsWith(".")
                    }
                }
    }
}
