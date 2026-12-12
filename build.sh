#!/bin/bash
# builds target/coldplunge-1.0.1.jar (sources only, like most Clojure libs) + pom
set -e; cd "$(dirname "$0")"; rm -rf target; mkdir -p target/jar/META-INF/maven/net.clojars.divelux/coldplunge
cp -r src/* resources/* target/jar/; cp LICENSE target/jar/META-INF/LICENSE
cp pom.xml target/jar/META-INF/maven/net.clojars.divelux/coldplunge/pom.xml
printf 'groupId=net.clojars.divelux\nartifactId=coldplunge\nversion=1.0.1\n' > target/jar/META-INF/maven/net.clojars.divelux/coldplunge/pom.properties
jar -c -f target/coldplunge-1.0.1.jar -C target/jar .; cp pom.xml target/coldplunge-1.0.1.pom
