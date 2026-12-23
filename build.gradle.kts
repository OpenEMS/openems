import org.gradle.api.InvalidUserDataException
import org.gradle.api.Project
import org.gradle.api.plugins.quality.Checkstyle
import org.gradle.api.plugins.quality.CheckstyleExtension
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.api.tasks.javadoc.Javadoc
import org.gradle.api.tasks.testing.Test
import org.gradle.api.tasks.testing.TestDescriptor
import org.gradle.api.tasks.testing.TestListener
import org.gradle.api.tasks.testing.TestResult
import org.gradle.external.javadoc.StandardJavadocDocletOptions
import org.gradle.testing.jacoco.tasks.JacocoReport
import java.io.File
import java.net.URI
import javax.xml.parsers.DocumentBuilderFactory

plugins {
	id("base")
	id("java")
	id("jacoco-report-aggregation")
	id("com.github.node-gradle.node")
	id("org.barfuin.gradle.jacocolog")
	id("org.sonarqube")
	id("openems.bundle-aggregates")	
}

repositories {
	mavenLocal()
	mavenCentral()
	gradlePluginPortal()
}

dependencyLocking {
	lockAllConfigurations()
}

dependencies {
	subprojects
		.filter { it.plugins.hasPlugin("biz.aQute.bnd") }
		.forEach { jacocoAggregation(project(it.path)) }
}

fun Project.isEdgeBundle(): Boolean =
	name.matches(Regex("io\\.openems\\.(common|core|edge|oem|shared|wrapper).*"))

fun Project.isBackendBundle(): Boolean =
	name.matches(Regex("io\\.openems\\.(backend|common|core|oem|shared|wrapper).*"))

fun Project.registerAppJarBuildTask(
	taskName: String,
	taskDescription: String,
	assembleTaskName: String,
	appProjectPath: String,
	appName: String,
	generatedJarRelativePath: String,
	outputProperty: String,
	outputEnvVar: String,
	defaultOutputFileName: String
) {
	tasks.register(taskName) {
		group = "OpenEMS-Build"
		description = taskDescription

		val assemble = tasks.named(assembleTaskName)
		val export = tasks.getByPath("$appProjectPath:export.$appName")
		val resolve = tasks.getByPath("$appProjectPath:resolve.$appName")

		dependsOn(assemble)
		dependsOn(export)
		dependsOn(resolve)

		resolve.mustRunAfter(assemble)
		export.mustRunAfter(resolve)

		/* force rebuild */
		export.outputs.upToDateWhen { false }
		outputs.upToDateWhen { false }

		doLast {
			val source = file(generatedJarRelativePath)
			val output = providers.gradleProperty(outputProperty)
				.orElse(providers.environmentVariable(outputEnvVar))
				.orElse(layout.buildDirectory.file(defaultOutputFileName).map { it.asFile.path })
				.map { file(it) }
				.get()

			output.delete()
			copy {
				from(source)
				into(output.parentFile)
				rename(source.name, output.name)
			}
			println("Built $output!")
		}
	}
}

val javaSource = providers.gradleProperty("java_source").get().toInt()
val javaTarget = providers.gradleProperty("java_target").get().toInt()
val isCI = providers.environmentVariable("CI").isPresent

java {
	toolchain {
		languageVersion.set(JavaLanguageVersion.of(javaSource))
	}
}

if (isCI) {
	println("CI environment detected - suppressing all compiler warnings")
}

/*
 * Setup multi-projects:
 * - setup bnd tasks
 * - disable report generation
 * - setup parallel execution
 */
subprojects {
	repositories {
		mavenCentral()
	}

	sonarqube {
		val scope = providers.gradleProperty("sonar.scope").orNull
		isSkipProject =
			(scope == "edge" && !project.isEdgeBundle()) ||
				(scope == "backend" && !project.isBackendBundle())
	}

	tasks.withType<JavaCompile>().configureEach {
		options.release.set(javaTarget)
		options.encoding = "UTF-8"
		options.isFork = true
		options.isIncremental = true

		if (isCI) {
			options.compilerArgs.addAll(listOf("-Xlint:none", "-nowarn"))
			options.isDeprecation = false
		}
	}

	tasks.withType<Test>().configureEach {
		useJUnitPlatform()
		maxParallelForks = (Runtime.getRuntime().availableProcessors() * 0.66).toInt().coerceAtLeast(1)
		reports {
			html.required.set(false)
			junitXml.required.set(false)
		}

		// Avoid Mockito inline self-attach warning on newer JDKs by passing Mockito as javaagent.
		// Enable native access for JNI libraries (jSerialComm, onewire) to avoid warnings on newer JDKs.
		jvmArgs("--enable-native-access=ALL-UNNAMED")
		doFirst {
			val mockitoAgentJar = classpath.files.firstOrNull { file ->
				file.name.startsWith("mockito-core-") && file.name.endsWith(".jar")
			}
			if (mockitoAgentJar != null) {
				val agentArg = "-javaagent:${mockitoAgentJar.absolutePath}"
				if (!(jvmArgs ?: emptyList()).contains(agentArg)) {
					jvmArgs(agentArg)
				}
			}
		}

		if (isCI) {
			testLogging {
				events("failed")
				exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
				showExceptions = true
				showStackTraces = true
				showCauses = true
			}

			addTestListener(object : TestListener {
				override fun beforeSuite(suite: TestDescriptor) = Unit
				override fun beforeTest(testDescriptor: TestDescriptor) = Unit
				override fun afterSuite(desc: TestDescriptor, result: TestResult) {
					if (desc.parent == null) {
						val shortName = path.takeLast(36)
						val padded = String.format("%36s", shortName)
						val icon = when (result.resultType) {
							TestResult.ResultType.SUCCESS -> "✅"
							TestResult.ResultType.FAILURE -> "❌"
							TestResult.ResultType.SKIPPED -> "ℹ️"
						}
						println(
							"> [$padded] Test summary: ${result.resultType} $icon " +
								"(${result.testCount} tests, " +
								"${result.successfulTestCount} passed, " +
								"${result.failedTestCount} failed, " +
								"${result.skippedTestCount} skipped)"
						)
					}
				}

				override fun afterTest(descriptor: TestDescriptor, result: TestResult) {
					if (result.failedTestCount > 0) {
						println("\n${descriptor.className}.${descriptor.name} FAILED")
						result.exception?.printStackTrace(System.out)
					}
				}
			})
		}
	}

	pluginManager.withPlugin("biz.aQute.bnd") {
		pluginManager.apply("checkstyle")
		pluginManager.apply("jacoco")

		// SBOM verification: collect this bundle's actually resolved compile/test
		// dependencies; the root task "verifyPomSbom" aggregates and checks them
		// against cnf/pom.xml. Runs per-project because Gradle does not allow
		// resolving another project's configurations from a root task.
		val sbomCollect = tasks.register("sbomCollect") {
			group = "OpenEMS-Verification"
			description = "Collects resolved compile/test dependencies for SBOM verification"

			doLast {
				val indexFile = rootProject.file("cnf/cache/pom-Maven Central.xml")

				// Force resolution of this project's classpaths first; this also
				// (re)generates the bnd index when cnf/pom.xml changed.
				val files = mutableSetOf<File>()
				for (taskName in listOf("compileJava", "compileTestJava")) {
					(tasks.findByName(taskName) as? JavaCompile)?.classpath?.files?.let { files.addAll(it) }
				}
				(tasks.findByName("test") as? Test)?.classpath?.files?.let { files.addAll(it) }

				if (!indexFile.exists()) {
					throw InvalidUserDataException("bnd index not found at ${indexFile.absolutePath}; run a build first")
				}
				val index = parseBndIndex(indexFile)
				val coords = mutableSetOf<String>()
				val unmapped = mutableSetOf<String>()
				for (f in files) {
					val normalizedPath = f.absoluteFile.normalize().path
					val c = index.pathToCoords[normalizedPath]
					if (c != null) coords.add(c) else unmapped.add(f.absolutePath)
				}

				val coordsFile = layout.buildDirectory.file("sbom/used-coords.txt").get().asFile
				coordsFile.parentFile.mkdirs()
				coordsFile.writeText(coords.sorted().joinToString("\n"))
				val unmappedFile = layout.buildDirectory.file("sbom/unmapped.txt").get().asFile
				unmappedFile.writeText(unmapped.sorted().joinToString("\n"))
			}
		}
		rootProject.tasks.matching { it.name == "verifyPomSbom" }.configureEach { dependsOn(sbomCollect) }

		tasks.withType<JacocoReport>().configureEach {
			reports {
				xml.required.set(true)
				csv.required.set(false)
				html.required.set(false)
			}
			// Exclude com.dalsemi.onewire
			classDirectories.setFrom(
				files(classDirectories.files.map {
					fileTree(it) {
						exclude("**/com/dalsemi/onewire/**")
					}
				})
			)
		}

		extensions.configure<CheckstyleExtension>("checkstyle") {
			toolVersion = providers.gradleProperty("checkstyle.toolVersion").get()
			configFile = file("${rootDir}/cnf/checkstyle.xml")
			maxWarnings = 0
			isIgnoreFailures = false
		}

		tasks.withType<Checkstyle>().configureEach {
			reports {
				xml.required.set(false)
				html.required.set(false)
				sarif.required.set(false)
			}
			minHeapSize = "512m"
			maxHeapSize = "2048m"
			// Exclude com.dalsemi.onewire
			exclude("**/com/dalsemi/onewire/*")
		}
	}
}

reporting {
    reports {
		// Choose a name like `jacocoXxxReport`, which will get you a `jacocoLogXxxCoverage` task:
		// ./gradlew jacocoLogAggregatedCoverage
        create<JacocoCoverageReport>("jacocoAggregatedReport") {
            testSuiteName = "test"
        }
    }
}

tasks.register("buildComponents") {
	subprojects.forEach { proj ->
		if (proj.tasks.names.contains("compileJava")) {
			dependsOn(proj.tasks.named("compileJava"))
			proj.tasks.withType<Test>().configureEach {
				testLogging {
					events("passed", "skipped", "failed", "standardOut", "standardError")
				}
			}
		}
	}
}

registerAppJarBuildTask(
	taskName = "buildEdge",
	taskDescription = "Build a Fat-Jar for the OpenEMS-Edge into build/openems-edge.jar",
	assembleTaskName = "assembleEdge",
	appProjectPath = ":io.openems.edge.application",
	appName = "EdgeApp",
	generatedJarRelativePath = "io.openems.edge.application/generated/distributions/executable/EdgeApp.jar",
	outputProperty = "oems.edge.output",
	outputEnvVar = "OEMS_EDGE_OUTPUT",
	defaultOutputFileName = "openems-edge.jar"
)

registerAppJarBuildTask(
	taskName = "buildBackend",
	taskDescription = "Build a Fat-Jar for the OpenEMS-Backend into build/openems-backend.jar",
	assembleTaskName = "assembleBackend",
	appProjectPath = ":io.openems.backend.application",
	appName = "BackendApp",
	generatedJarRelativePath = "io.openems.backend.application/generated/distributions/executable/BackendApp.jar",
	outputProperty = "oems.backend.output",
	outputEnvVar = "OEMS_BACKEND_OUTPUT",
	defaultOutputFileName = "openems-backend.jar"
)

registerAppJarBuildTask(
	taskName = "buildBackendEdge",
	taskDescription = "Build a Fat-Jar for the OpenEMS-Backend-Edge-App into build/openems-backend-edge.jar",
	assembleTaskName = "assembleBackend",
	appProjectPath = ":io.openems.backend.edge.application",
	appName = "BackendEdgeApp",
	generatedJarRelativePath = "io.openems.backend.edge.application/generated/distributions/executable/BackendEdgeApp.jar",
	outputProperty = "oems.backend.edge.output",
	outputEnvVar = "OEMS_BACKEND_EDGE_OUTPUT",
	defaultOutputFileName = "openems-backend-edge.jar"
)

/*
 * Javadoc
 */
tasks.register<Javadoc>("buildAggregatedJavadocs") {
	description = "Generate javadocs from all child projects as if it was a single project"
	group = "Documentation"
	destinationDir = layout.buildDirectory.dir("www/javadoc").get().asFile
	title = "OpenEMS Javadoc"

	subprojects.forEach { proj ->
		proj.tasks.withType<Javadoc>().forEach { javadocTask ->
			(javadocTask.options as StandardJavadocDocletOptions).encoding = "UTF-8"
			(options as StandardJavadocDocletOptions).addStringOption("Xdoclint:none", "-quiet")
			source(javadocTask.source)
			classpath += javadocTask.classpath
			exclude(javadocTask.excludes)
			include(javadocTask.includes)
		}
	}
}

/*
 * Copies Bundle documentation files to doc.
 */
tasks.register("copyBundleDocs") {
	doLast {
		// define target files
		val targets = mapOf(
			"core" to "edge/core.d",
			"controller" to "edge/controller.d",
			"scheduler" to "edge/scheduler.d",
			"nature" to "edge/nature.d",
			"bridge" to "edge/bridge.d",
			"deviceService" to "edge/device_service.d",
			"predictor" to "edge/predictor.d",
			"tariff" to "edge/tariff.d",
			"timedata" to "edge/timedata.d",
			"backendService" to "backend/service.d"
		)

		// initialize target files and directories
		val basePath = "${projectDir.path}/doc/modules/ROOT/pages/"
		targets.values.forEach { target ->
			delete(fileTree("$basePath$target") {
				include("**/*")
			})
		}

		// Collect entries for all targets
		val targetEntries = mutableMapOf<String, MutableList<Map<String, String>>>()

		subprojects.forEach { proj ->
			val bundleDocFolder = proj.file("doc/openems.io")
			val bundleReadme = proj.file("readme.adoc")
			if (!bundleDocFolder.isDirectory && !bundleReadme.isFile) {
				return@forEach
			}

			val bundle = proj.name
			if (bundle in listOf("io.openems.edge.core", "io.openems.core.referencetarget")) {
				return@forEach
			}

			var targetKey: String? = null

			if (bundle.startsWith("io.openems.edge.")) {
				val edgeBundle = bundle.removePrefix("io.openems.edge.")
				targetKey = when {
					edgeBundle in listOf(
						"energy",
						"common",
						"evcs.ocpp.common",
						"ess.cluster",
						"evcs.cluster",
						"evcs.core",
						"evse.electricvehicle",
						"ess.generic",
						"evcs.ocpp.server",
						"simulator",
						"pvinverter.cluster"
					) -> "core"
					edgeBundle.endsWith(".api") -> "nature"
					edgeBundle.startsWith("controller.") -> "controller"
					edgeBundle.startsWith("scheduler.") -> "scheduler"
					edgeBundle.startsWith("bridge.") -> "bridge"
					edgeBundle.startsWith("predictor.") -> "predictor"
					edgeBundle.startsWith("timeofusetariff.") -> "tariff"
					edgeBundle.startsWith("timedata.") -> "timedata"
					else -> "deviceService"
				}
			} else if (bundle.startsWith("io.openems.backend.")) {
				val backendBundle = bundle.removePrefix("io.openems.backend.")
				targetKey = when {
					backendBundle.startsWith("timedata.") -> "backendService"
					backendBundle.startsWith("metadata.") -> "backendService"
					else -> null
				}
				if (targetKey == null) {
					return@forEach
				}
			} else if (bundle.startsWith("io.openems.common.")) {
				val commonBundle = bundle.removePrefix("io.openems.common.")
				if (commonBundle.startsWith("tariff.")) {
					targetKey = "tariff"
				} else if (commonBundle.startsWith("bridge.")) {
					return@forEach
				}
			} else if (bundle.startsWith("io.openems.wrapper") || bundle.startsWith("io.openems.oem.")) {
				return@forEach
			}

			if (targetKey == null) {
				throw InvalidUserDataException("Bundle type is unknown for $bundle")
			}

			val target = targets.getValue(targetKey)

			// Find readme.adoc from the bundle's directory
			if (bundleReadme.isFile) {
				val readmeFile = "$bundle.adoc"
				val title = bundleReadme.bufferedReader().use { r ->
					r.readLine().replaceFirst(Regex("^= "), "")
				}
				copy {
					from(bundleReadme.toPath())
					into("$basePath$target")
					rename { readmeFile }
				}

				// collect entries for target
				targetEntries.getOrPut(targetKey) { mutableListOf() }
					.add(mapOf("path" to "$target/$readmeFile", "title" to title))
			}

			// Copy docs folder
			if (bundleDocFolder.isDirectory) {
				copy {
					from(bundleDocFolder)
					into("$basePath$target/$bundle")
				}

				// Find adoc files and add them to navigation
				bundleDocFolder.walkTopDown()
					.filter { it.isFile && it.extension.equals("adoc", ignoreCase = true) }
					.forEach { sourceFile ->
						val relativePath = bundleDocFolder.toPath()
							.relativize(sourceFile.toPath())
							.joinToString("/")
						val title = sourceFile.bufferedReader().use { r ->
							r.readLine().replaceFirst(Regex("^= "), "")
						}
						targetEntries.getOrPut(targetKey) { mutableListOf() }
							.add(mapOf("path" to "$target/$bundle/$relativePath", "title" to title))
					}
			}
		}

		// Sort and write entries for all targets
		targetEntries.forEach { (targetKey, entries) ->
			val target = targets.getValue(targetKey)
			val nav = File("$basePath$target/_nav.adoc")
			nav.writeText("")
			entries.sortedBy { it.getValue("title").lowercase() }.forEach { entry ->
				nav.appendText("* xref:${entry.getValue("path")}[${entry.getValue("title")}]\n")
			}
		}
	}
}

/*
 * Build Antora docs
 */
tasks.register("buildAntoraDocs") {
	group = "Documentation"
	dependsOn(":doc:buildAntoraDocs")
	dependsOn(":copyBundleDocs")

	mustRunAfter(":copyBundleDocs")

	val source = file("doc/build/www")
	val output = layout.buildDirectory.dir("www").get().asFile

	doLast {
		output.deleteRecursively()
		copy {
			from(source)
			into(output)
		}
		source.deleteRecursively()

		println("Built $output!")
	}
}

/*
 * SBOM Verification
 *
 * Ensures cnf/pom.xml is a complete SBOM: every Maven artifact that is actually
 * resolved onto a compile/test classpath or into an application runtime
 * (-runbundles/-runfw in *.bndrun files) must be explicitly declared in
 * cnf/pom.xml. The build fails otherwise.
 *
 * How it works:
 * 1. Each bundle project task "sbomCollect" resolves its own compileJava/
 *    compileTestJava/test classpaths (ground truth of what bnd resolved) and
 *    maps the files to Maven coordinates using the bnd repository index
 *    (cnf/cache/pom-Maven Central.xml, generated during the build).
 * 2. The root task "verifyPomSbom" aggregates the collected coordinates and
 *    additionally resolves the runtime bundles of all *.bndrun files via the
 *    same index (OSGi version range matching).
 * 3. Everything used must be declared in cnf/pom.xml, and everything
 *    declared must be used. Both directions fail the build. Declarations
 *    whose comment contains "verifyPomSbom: exempt" are excluded from the
 *    unused check (build tools resolved outside the bnd repository).
 *
 * Note: the bnd index is (re)generated when classpaths are resolved, so this
 * task also works on a fresh checkout; in CI it runs after the resolve tasks.
 */

data class BndIndex(
	val pathToCoords: Map<String, String>,
	val bsnToVersions: Map<String, List<Pair<String, String>>>
)

data class DeclaredCoordinates(
	val all: Set<String>,
	val exemptFromUnusedCheck: Set<String>
)

fun parseDeclaredCoordinates(pomFile: File): DeclaredCoordinates {
	val all = mutableSetOf<String>()
	val exempt = mutableSetOf<String>()
	val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(pomFile)
	val dependencies = doc.getElementsByTagName("dependency")
	for (i in 0 until dependencies.length) {
		val dep = dependencies.item(i) as org.w3c.dom.Element
		val groupId = dep.getElementsByTagName("groupId").item(0)?.textContent?.trim() ?: continue
		val artifactId = dep.getElementsByTagName("artifactId").item(0)?.textContent?.trim() ?: continue
		val version = dep.getElementsByTagName("version").item(0)?.textContent?.trim() ?: continue
		val coords = "$groupId:$artifactId:$version"
		all.add(coords)
		// Entries whose comment contains "verifyPomSbom: exempt" are build tools
		// resolved outside the bnd repository (e.g. the bnd Gradle plugin); they
		// never appear on a classpath and are excluded from the unused check.
		val children = dep.childNodes
		for (j in 0 until children.length) {
			val node = children.item(j)
			if (node.nodeType == org.w3c.dom.Node.COMMENT_NODE
				&& node.nodeValue.contains("verifyPomSbom: exempt")
			) {
				exempt.add(coords)
			}
		}
	}
	return DeclaredCoordinates(all, exempt)
}

fun parseBndIndex(indexFile: File): BndIndex {
	val pathToCoords = mutableMapOf<String, String>()
	val bsnToVersions = mutableMapOf<String, MutableList<Pair<String, String>>>()
	val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(indexFile)
	val resources = doc.getElementsByTagName("resource")
	for (i in 0 until resources.length) {
		val res = resources.item(i) as org.w3c.dom.Element
		var bsn: String? = null
		var bundleVersion: String? = null
		var coords: String? = null
		var url: String? = null
		val capabilities = res.getElementsByTagName("capability")
		for (j in 0 until capabilities.length) {
			val cap = capabilities.item(j) as org.w3c.dom.Element
			val attrs = mutableMapOf<String, String>()
			val attrNodes = cap.getElementsByTagName("attribute")
			for (k in 0 until attrNodes.length) {
				val attr = attrNodes.item(k) as org.w3c.dom.Element
				attrs[attr.getAttribute("name")] = attr.getAttribute("value")
			}
			when (cap.getAttribute("namespace")) {
				"osgi.identity" -> {
					bsn = attrs["osgi.identity"]
					bundleVersion = attrs["version"]
				}
				"bnd.maven" -> {
					val g = attrs["maven-groupId"]
					val a = attrs["maven-artifactId"]
					val v = attrs["maven-version"]
					if (g != null && a != null && v != null) coords = "$g:$a:$v"
				}
				"osgi.content" -> url = attrs["url"]
			}
		}
		if (coords != null) {
			if (url != null && url.startsWith("file:")) {
				// Normalize to canonical absolute path for cross-platform comparison.
				// Handles Windows drive letters/backslashes and URL-encoded characters (e.g. %20).
				val path = try {
					File(URI.create(url)).absoluteFile.normalize().path
				} catch (e: Exception) {
					url.removePrefix("file:")
				}
				pathToCoords[path] = coords
			}
			if (bsn != null && bundleVersion != null) {
				bsnToVersions.getOrPut(bsn) { mutableListOf() }.add(bundleVersion to coords)
			}
		}
	}
	return BndIndex(pathToCoords, bsnToVersions)
}

data class OsgiVersion(val major: Int, val minor: Int, val micro: Int, val qualifier: String) : Comparable<OsgiVersion> {
	override fun compareTo(other: OsgiVersion): Int {
		if (major != other.major) return major.compareTo(other.major)
		if (minor != other.minor) return minor.compareTo(other.minor)
		if (micro != other.micro) return micro.compareTo(other.micro)
		return qualifier.compareTo(other.qualifier)
	}
}

fun parseOsgiVersion(value: String): OsgiVersion {
	val parts = value.trim().split('.')
	fun num(i: Int) = parts.getOrNull(i)?.takeWhile { it.isDigit() }?.toIntOrNull() ?: 0
	val qualifier = if (parts.size > 3) parts.subList(3, parts.size).joinToString(".") else ""
	return OsgiVersion(num(0), num(1), num(2), qualifier)
}

fun inOsgiRange(version: OsgiVersion, range: String?): Boolean {
	if (range.isNullOrBlank()) return true
	val r = range.trim()
	if (r.startsWith("[") || r.startsWith("(")) {
		val match = Regex("^([\\[\\(])([^,]+),([^\\]\\)]+)([\\]\\)])$").matchEntire(r) ?: return true
		val low = parseOsgiVersion(match.groupValues[2])
		val high = parseOsgiVersion(match.groupValues[3])
		val lowOk = if (match.groupValues[1] == "[") version >= low else version > low
		val highOk = if (match.groupValues[4] == "]") version <= high else version < high
		return lowOk && highOk
	}
	return version >= parseOsgiVersion(r)
}

fun readBndProperty(file: File, name: String): String? {
	val lines = file.readLines()
	for (i in lines.indices) {
		val line = lines[i]
		if (line.startsWith("$name:")) {
			var value = line.substring(name.length + 1)
			var j = i
			while (value.trimEnd().endsWith("\\") && j + 1 < lines.size) {
				value = value.trimEnd().dropLast(1) + "\n" + lines[j + 1]
				j++
			}
			return value
		}
	}
	return null
}

fun splitBndEntries(value: String): List<Pair<String, String?>> {
	val entries = mutableListOf<String>()
	val current = StringBuilder()
	var inQuotes = false
	for (ch in value) {
		if (ch == '\'' || ch == '"') inQuotes = !inQuotes
		if (ch == ',' && !inQuotes) {
			entries.add(current.toString())
			current.clear()
		} else {
			current.append(ch)
		}
	}
	if (current.isNotBlank()) entries.add(current.toString())
	return entries.mapNotNull { entry ->
		val parts = entry.trim().split(';')
		val key = parts[0].trim()
		if (key.isEmpty()) return@mapNotNull null
		val version = parts.drop(1).firstOrNull { it.trim().startsWith("version=") }
			?.substringAfter('=')?.trim()?.trim('\'', '"')
		key to version
	}
}

tasks.register("verifyPomSbom") {
	group = "OpenEMS-Verification"
	description = "Fails if resolved compile/test/runtime dependencies and cnf/pom.xml declarations do not match exactly"

	doLast {
		val pomFile = file("cnf/pom.xml")
		val indexFile = file("cnf/cache/pom-Maven Central.xml")
		if (!indexFile.exists()) {
			throw InvalidUserDataException("bnd index not found at ${indexFile.absolutePath}; run a build first (e.g. ./gradlew build verifyPomSbom)")
		}
		val declared = parseDeclaredCoordinates(pomFile)
		val index = parseBndIndex(indexFile)

		// 1. compile/test usage collected by the per-project "sbomCollect" tasks
		val used = mutableSetOf<String>()
		var unmappedFiles = 0
		val unmappedFilePaths = mutableListOf<String>()
		for (p in subprojects) {
			val coordsFile = p.layout.buildDirectory.file("sbom/used-coords.txt").get().asFile
			if (coordsFile.exists()) used.addAll(coordsFile.readLines().filter { it.isNotBlank() })
			val unmappedFile = p.layout.buildDirectory.file("sbom/unmapped.txt").get().asFile
			if (unmappedFile.exists()) {
				val lines = unmappedFile.readLines().filter { it.isNotBlank() }
				unmappedFiles += lines.count()
				unmappedFilePaths.addAll(lines.map { "${p.name}: $it" })
			}
		}

		// 2. runtime usage from *.bndrun files (-runbundles and -runfw)
		val runtimeUnmapped = mutableListOf<String>()
		for (bndrun in fileTree(rootDir) { include("io.openems.*/*.bndrun") }) {
			for (prop in listOf("-runbundles", "-runfw")) {
				val value = readBndProperty(bndrun, prop) ?: continue
				for ((bsn, range) in splitBndEntries(value)) {
					if (bsn.startsWith("io.openems.")) continue
					val candidates = index.bsnToVersions[bsn].orEmpty()
						.filter { (v, _) -> inOsgiRange(parseOsgiVersion(v), range) }
					val best = candidates.maxByOrNull { parseOsgiVersion(it.first) }
					if (best != null) {
						used.add(best.second)
					} else {
						runtimeUnmapped.add("${bndrun.name}#$prop: $bsn ${range ?: ""}")
					}
				}
			}
		}

		val gaps = (used - declared.all).toSortedSet()
		val unused = (declared.all - used - declared.exemptFromUnusedCheck).toSortedSet()

		println("Declared in cnf/pom.xml:            ${declared.all.size}" +
			" (${declared.exemptFromUnusedCheck.size} exempt from unused check)")
		println("Actually used (compile/test/run):   ${used.size}")
		println("Classpath files not in bnd index:   $unmappedFiles (project outputs/local libs)")
		if (unmappedFilePaths.isNotEmpty()) {
			// Show checked-in JARs that are not Maven dependencies (e.g. lib/*.jar).
			// Exclude project outputs (build/, bin/, generated/) and deduplicate by file name.
			val localJars = unmappedFilePaths
				.filter { it.endsWith(".jar") }
				.filter { !it.contains("/build/") && !it.contains("/bin/") && !it.contains("/generated/") }
				.distinct()
				.sorted()
			if (localJars.isNotEmpty()) {
				println("")
				println("NOTE: ${localJars.size} checked-in JARs are not tracked in the SBOM:")
				localJars.forEach { println("  ? $it") }
			}
		}
		if (runtimeUnmapped.isNotEmpty()) {
			println("")
			println("ERROR: ${runtimeUnmapped.size} runtime entries could not be mapped to Maven coordinates:")
			runtimeUnmapped.forEach { println("  ? $it") }
			println("")
			println("These bundles are referenced in .bndrun files but not resolvable from cnf/pom.xml.")
			println("Either add the missing dependency to cnf/pom.xml or remove the reference from the .bndrun file.")
			throw InvalidUserDataException("SBOM verification failed: ${runtimeUnmapped.size} unmapped runtime entries")
		}
		if (gaps.isNotEmpty()) {
			println("")
			println("ERROR: ${gaps.size} used dependencies are NOT declared in cnf/pom.xml:")
			gaps.forEach { println("  + $it") }
			println("")
			println("Add the missing dependencies to cnf/pom.xml (see AGENTS.md).")
			throw InvalidUserDataException("SBOM verification failed: ${gaps.size} undeclared dependencies")
		}
		if (unused.isNotEmpty()) {
			println("")
			println("ERROR: ${unused.size} declared dependencies are not used on any classpath or runtime:")
			unused.forEach { println("  - $it") }
			println("")
			println("Remove the unused dependencies from cnf/pom.xml (see AGENTS.md).")
			throw InvalidUserDataException("SBOM verification failed: ${unused.size} unused declarations")
		}
		println("")
		println("SBOM verification PASSED: declared and used dependencies match exactly")
	}
}
