# Development Notes

## Modules

Maintain modules for every supported patch version of Elasticsearch i.e.:
* es-7.6.2
* es-7.10.2

### Adding a new Elasticsearch version

1. Copy the closest existing module directory (e.g. `cp -r es-8.19.18 es-<new>`)
   and set `<elasticsearch.version>` in its `pom.xml`. Adjust the
   `maven.compiler`/`<release>` settings and `java.version` in
   `plugin-descriptor.properties` to match the JDK that version of
   Elasticsearch requires.
2. Add a `<module>` entry to the matching **era profile** in the parent
   `pom.xml` (see below). The CI configuration does **not** need to change.
3. Build against the real artifacts (`mvn -pl es-<new> verify`) and fix any
   Elasticsearch API changes.

### Era profiles and JDK requirements

Modules are grouped into two `activeByDefault` profiles in the parent `pom.xml`
so that CI can build each group with the JDK it needs:

* `legacy` — Elasticsearch modules older than 9.x, built with **JDK 17**.
* `v9` — Elasticsearch 9.x modules, built with **JDK 21** (ES 9 artifacts are
  Java 21 bytecode and will not compile or run on JDK 17).

Both profiles are active by default, so a plain `mvn` build (no `-P`) still
builds every module — this requires a JDK that can build every era (JDK 21).
To build a single era: `mvn -P legacy ...` or `mvn -P v9 ...`. Note that
activating any profile explicitly (including `-Pgpg`) deactivates the
`activeByDefault` era profiles, so CI always passes the era profile explicitly
alongside `gpg` (e.g. `-P gpg,v9`).


## Releasing

Versioning uses Maven's revision mechanism (cf. https://maven.apache.org/maven-ci-friendly.html). Tag the release and push. The CI pipeline automatically derives the corresponding version from the tag name.

After the plugin was released for a specific ES version the `revision` property in the parent pom needs **not** to be changed. There may come more ES versions for which the same plugin version will be released. Only if the functionality of the plugin is changed the `revision` property in the parent pom needs to be changed to the next snapshot version.
 
Tag names must have the form:

```
v<major>.<minor>.<patch>_<es-modules>
```

Where `es-modules` is a comma separated list of the modules that should be released. E.g. in order to release version `1.3.0` of the modules `es-7.6.2` and `es-7.10.2` the following tag has to be created:

```
v1.0.0_es-7.6.2,es-7.10.2
```

Tagging (and thereby releasing) can also be done for each module separately. 

The build pipeline automatically publishes the artifacts to GitHub, Maven Central and Cloudsmith.

## Misc.

### Initial build of the plugin

Plugin was based on the DateHistogramAggregator

* Copy the DateHistogramAggregator and all of the related classes to a new package
* Rename to ProportionalSumAggregator
* Add the start and end fields to the builder, following the same pattern as the existing fields


### Intellij

When running tests using Intellij, change the `Shorted command line` option in the `Run/Debug Configurations` to use `JAR Manifest`, otherwise the tests will complain about "jar hell".

