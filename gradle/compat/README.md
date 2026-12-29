Each optional integration keeps its repositories and dependencies in its own
`<name>.gradle` file here. `build.gradle` applies every `*.gradle` in this folder,
so integrations do not edit `build.gradle` itself.
