# vasanthi candidate compile failure
Source: 543957161c3f9bf576bf7dd4107c599371e03df8
```
> Task :vasanthi:checkKotlinGradlePluginConfigurationErrors SKIPPED
> Task :vasanthi:preBuild UP-TO-DATE
> Task :vasanthi:preDebugBuild UP-TO-DATE
> Task :vasanthi:checkDebugAarMetadata FAILED
gradle/actions: Writing build results to /home/runner/work/_temp/.gradle-actions/build-results/compile-1796778792060.json

FAILURE: Build failed with an exception.

* What went wrong:
Execution failed for task ':vasanthi:checkDebugAarMetadata'.
> Could not resolve all files for configuration ':vasanthi:debugRuntimeClasspath'.
   > Failed to transform tensorflow-lite-2.16.1.aar (org.tensorflow:tensorflow-lite:2.16.1) to match attributes {artifactType=android-aar-metadata, org.gradle.category=library, org.gradle.libraryelements=jar, org.gradle.status=release, org.gradle.usage=java-runtime}.
      > Could not download tensorflow-lite-2.16.1.aar (org.tensorflow:tensorflow-lite:2.16.1)
         > Could not get resource 'https://repo.maven.apache.org/maven2/org/tensorflow/tensorflow-lite/2.16.1/tensorflow-lite-2.16.1.aar'.
            > Could not HEAD 'https://repo.maven.apache.org/maven2/org/tensorflow/tensorflow-lite/2.16.1/tensorflow-lite-2.16.1.aar'. Received status code 429 from server: Too Many Requests
   > Failed to transform tensorflow-lite-api-2.16.1.aar (org.tensorflow:tensorflow-lite-api:2.16.1) to match attributes {artifactType=android-aar-metadata, org.gradle.category=library, org.gradle.libraryelements=jar, org.gradle.status=release, org.gradle.usage=java-runtime}.
--
> Run with --info or --debug option to get more log output.
> Run with --scan to get full insights.
> Get more help at https://help.gradle.org.

* Exception is:
org.gradle.api.tasks.TaskExecutionException: Execution failed for task ':vasanthi:checkDebugAarMetadata'.
	at org.gradle.api.internal.tasks.execution.CatchExceptionTaskExecuter.execute(CatchExceptionTaskExecuter.java:38)
	at org.gradle.api.internal.tasks.execution.EventFiringTaskExecuter$1.executeTask(EventFiringTaskExecuter.java:77)
--
BUILD FAILED in 17s
1 actionable task: 1 executed
```
