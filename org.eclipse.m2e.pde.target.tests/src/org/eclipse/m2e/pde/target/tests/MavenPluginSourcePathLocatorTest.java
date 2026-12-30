/*******************************************************************************
 * Copyright (c) 2026 Vector Informatik GmbH and others
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License 2.0 which is available at
 * https://www.eclipse.org/legal/epl-2.0.
 *
 * SPDX-License-Identifier: EPL-2.0
 *******************************************************************************/
package org.eclipse.m2e.pde.target.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

import org.eclipse.core.runtime.IPath;
import org.eclipse.core.runtime.NullProgressMonitor;
import org.eclipse.m2e.core.MavenPlugin;
import org.eclipse.m2e.core.embedder.IMavenConfiguration;
import org.eclipse.m2e.pde.target.MavenPluginSourcePathLocator;
import org.eclipse.pde.core.plugin.IPluginBase;
import org.eclipse.pde.internal.core.PDEState;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@SuppressWarnings("restriction")
public class MavenPluginSourcePathLocatorTest {

	@TempDir
	Path tempDir;

	private final IMavenConfiguration configuration = MavenPlugin.getMavenConfiguration();
	private String originalUserSettings;
	private Path sources;

	@BeforeEach
	void setUpLocalRepositoryWithSources() throws Exception {
		Path localRepository = tempDir.resolve("local");
		Path artifactFolder = Files.createDirectories(localRepository.resolve("org/example/some-artifact/1.0.0"));
		sources = Files.createFile(artifactFolder.resolve("some-artifact-1.0.0-sources.jar"));

		// Offline, so that the test never accesses the network
		Path settings = Files.writeString(tempDir.resolve("settings.xml"), """
				<settings>
				  <localRepository>%s</localRepository>
				  <offline>true</offline>
				</settings>
				""".formatted(localRepository));
		originalUserSettings = configuration.getUserSettingsFile();
		configuration.setUserSettingsFile(settings.toString());
	}

	@AfterEach
	void restoreSettings() throws Exception {
		configuration.setUserSettingsFile(originalUserSettings);
	}

	@Test
	void sourcesOfBinaryBundleAreLookedUp() throws Exception {
		IPluginBase bundle = createBundle("some.bundle", Map.of());

		assertEquals(IPath.fromPath(sources), new MavenPluginSourcePathLocator().locateSource(bundle));
	}

	@Test
	void sourcesOfSourceBundleAreNotLookedUp() throws Exception {
		IPluginBase sourceBundle = createBundle("some.bundle.source",
				Map.of("Eclipse-SourceBundle", "some.bundle;version=\"1.0.0\";roots:=\".\""));

		assertNull(new MavenPluginSourcePathLocator().locateSource(sourceBundle));
	}

	// Source bundles contain the same Maven metadata as the binary bundle
	private IPluginBase createBundle(String symbolicName, Map<String, String> additionalHeaders) throws Exception {
		Manifest manifest = new Manifest();
		Attributes attributes = manifest.getMainAttributes();
		attributes.putValue("Manifest-Version", "1.0");
		attributes.putValue("Bundle-ManifestVersion", "2");
		attributes.putValue("Bundle-SymbolicName", symbolicName);
		attributes.putValue("Bundle-Version", "1.0.0");
		additionalHeaders.forEach(attributes::putValue);

		Path jar = tempDir.resolve(symbolicName + "_1.0.0.jar");
		try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar), manifest)) {
			out.putNextEntry(new JarEntry("META-INF/maven/org.example/some-artifact/pom.properties"));
			out.write("groupId=org.example\nartifactId=some-artifact\nversion=1.0.0\n".getBytes(StandardCharsets.UTF_8));
		}
		PDEState state = new PDEState(new URI[] { jar.toUri() }, false, false, new NullProgressMonitor());
		return state.getTargetModels()[0].getPluginBase();
	}

}
