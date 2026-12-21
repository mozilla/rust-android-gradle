package com.nishtahir

import org.gradle.api.GradleException
import org.gradle.testkit.runner.BuildResult
import org.gradle.testkit.runner.TaskOutcome
import spock.lang.Unroll

import com.nishtahir.Versions


@MultiVersionTest
class CargoBuildTest extends AbstractTest {
    @Unroll
    def "cargoBuild is invoked with #gradleVersion and Android plugin #androidVersion"() {
        given:
        SimpleAndroidApp.builder(temporaryFolder.root, cacheDir)
                .withAndroidVersion(androidVersion)
                .withKotlinDisabled()
                // TODO: .withCargo(...)
                .build()
                .writeProject()

        SimpleCargoProject.builder(temporaryFolder.root)
            .withTargets(["x86_64"])
            .build()
            .writeProject()

        when:
        BuildResult buildResult = withGradleVersion(gradleVersion.version)
                .withProjectDir(temporaryFolder.root)
                .withArguments('mergeDebugJniLibFolders', '--info', '--stacktrace')
                // .withDebug(true)
                .build()

        // To ease debugging.
        temporaryFolder.root.eachFileRecurse {
            println(it)
        }

        then:
        buildResult.task(':app:cargoBuild').outcome == TaskOutcome.SUCCESS
        buildResult.task(':library:cargoBuild').outcome == TaskOutcome.SUCCESS
        buildResult.task(':app:cargoBuildX86_64').outcome == TaskOutcome.SUCCESS
        buildResult.task(':library:cargoBuildX86_64').outcome == TaskOutcome.SUCCESS
        new File(temporaryFolder.root, "app/build/rustJniLibs/android/x86_64/librust.so").exists()
        new File(temporaryFolder.root, "library/build/rustJniLibs/android/x86_64/librust.so").exists()
        new File(temporaryFolder.root, "app/build/intermediates/merged_jni_libs/debug/mergeDebugJniLibFolders/out/x86_64/librust.so").exists()
        new File(temporaryFolder.root, "library/build/intermediates/merged_jni_libs/debug/mergeDebugJniLibFolders/out/x86_64/librust.so").exists()

        where:
        [androidVersion, gradleVersion] << TestVersions.allCandidateTestVersions.entries().collect { [it.key, it.value] }
    }

    @Unroll
    def "exec works with the configuration cache with #gradleVersion and Android plugin #androidVersion"() {
        given:
        SimpleAndroidApp.builder(temporaryFolder.root, cacheDir)
                .withAndroidVersion(androidVersion)
                .withKotlinDisabled()
                .build()
                .writeProject()

        SimpleCargoProject.builder(temporaryFolder.root)
            .withTargets(["x86_64"])
            .build()
            .writeProject()

        file("library/build.gradle") << """
            cargo {
                exec = { spec, toolchain ->
                    println("exec called for " + toolchain.platform)
                }
            }
        """.stripIndent()

        // Creating this directory during the first build would invalidate the configuration cache.
        file("library/build/rustJniLibs/android").mkdirs()

        when:
        def results = (1..2).collect {
            withGradleVersion(gradleVersion.version)
                    .withProjectDir(temporaryFolder.root)
                    .withArguments(':library:cargoBuild', '--configuration-cache', '--stacktrace')
                    .build()
        }

        then:
        results[1].output.contains("Configuration cache entry reused.")
        results.every { it.output.contains("exec called for x86_64") }

        where:
        [androidVersion, gradleVersion] << TestVersions.allCandidateTestVersions.entries().collect { [it.key, it.value] }
    }
}
