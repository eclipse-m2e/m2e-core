# How to... develop and debug m2e and lemminx-maven integration

This document gathers answers to main questions about technical process to troubleshot or improve m2e and lemminx-maven integration

## How to try getting more information logged of lemminx-maven while developing m2e

XML Language Server and Lemminx-maven extension used in Lemminx POM Editor are able to log more information than only severe errors and exceptions that may occur during the Editor work.

See [Enable java.util.logging in the XML Language Server process](https://github.com/eclipse/wildwebdeveloper/blob/master/TIPS_and_FAQ.md#enable-javautillogging-in-the-xml-language-server-process) for details.
 
## How to try a different build of lemminx-maven while developing m2e

In your development IDE, make sure this `org.eclipse.m2e.editor.lemminx` plugin is part of the workspace and can be resolved and built normally (no error marker).
Then simply update the `lemminx-maven` dependency in m2e's `target-platform.target` file to the version you're willing to work with.
If necessary you can reference a modified version only installed into your local Maven cache.
Then running as Eclipse Application will use the new jar for lemminx-maven.

## How to build m2e main with the latest builds from lemminx-maven

Update `lemminx-maven` dependency in m2e's `target-platform.target` file to use the desired snapshot version.

## How can I debug Eclipse IDE with m2e and the LemMinX-Maven instance it's using, at the same time

0. You need Eclipse Plugin Development Environment installed in your IDE.
1. Get the code of lemminx-maven in your workspace, in a version that matches the one in org.eclipse.m2e.editor.lemminx. You can see the version of lemminx-maven in the pom.xml of this module.
2. Put breakpoints in code of Lemminx-Maven to see what step is going wrong.
3. Create an "Eclipse Application" launch configuration for a child Eclipse IDE which does contain org.eclipse.m2e.editor.lemminx plugin and its depenndencies
4. Tweak the launch configuration Java settings to add `-Dorg.eclipse.wildwebdeveloper.xml.internal.XMLLanguageServer.debugPort=8000`
5. Launch it
6. Ensure all XML files are closed (Language Server is stopped)
7. Configure the child Eclipse IDE properly for your test (Maven settings and so on)
8. Open a pom.xml file of your choice
9. In the development Eclipse IDE instance (where you have the source code of lemminx-maven), create a Remote Debug Config for lemminx-maven on port 8080 and start it
=> You're now ready to debug the language server in typical m2e use-case
10. To repeat the initialization steps without restarting the whole child Eclipse IDE, just close all XML editors from child Eclipse IDE (that will stop the language server) and reopen a XML file and reconnect via remote debugger
