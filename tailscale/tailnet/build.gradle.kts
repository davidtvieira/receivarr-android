// The Go code (../go) as an Android library: build.sh puts tailnet.aar here.
configurations.maybeCreate("default")
artifacts.add("default", file("tailnet.aar"))
