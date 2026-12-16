/*******************************************************************************
 * Copyright (c) 2026 Aleksandar Kurtakov and others.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *      Aleksandar Kurtakov - initial API and implementation
 *******************************************************************************/

package org.eclipse.m2e.tests.common;

import static org.eclipse.m2e.tests.common.MavenProjectHelpers.driveEvents;
import static org.eclipse.m2e.tests.common.MavenProjectHelpers.monitor;
import static org.eclipse.m2e.tests.common.MavenProjectHelpers.setAutoBuilding;
import static org.eclipse.m2e.tests.common.MavenProjectHelpers.setAutomaticallyUpdateConfiguration;
import static org.eclipse.m2e.tests.common.MavenProjectHelpers.waitForJobsToComplete;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Hashtable;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ExtensionContext.Namespace;
import org.junit.jupiter.api.extension.TestWatcher;

import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.jdt.core.JavaCore;
import org.eclipse.swt.SWT;
import org.eclipse.swt.events.SelectionListener;
import org.eclipse.swt.layout.FillLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.ui.IWorkbenchPage;
import org.eclipse.ui.IWorkbenchWindow;
import org.eclipse.ui.PlatformUI;

import org.eclipse.m2e.core.MavenPlugin;
import org.eclipse.m2e.core.embedder.IMavenConfiguration;
import org.eclipse.m2e.core.internal.MavenPluginActivator;
import org.eclipse.m2e.core.internal.lifecyclemapping.LifecycleMappingFactory;
import org.eclipse.m2e.jdt.MavenJdtPlugin;
import org.eclipse.m2e.jdt.internal.BuildPathManager;


/**
 * Prepares a clean workspace for each test and cleans it up afterwards:
 * <ul>
 * <li>turns off auto-building and automatic configuration updates,</li>
 * <li>pauses the project refresh and the source download jobs,</li>
 * <li>uses {@code settings.xml} of the test bundle as Maven user settings if it exists,</li>
 * <li>makes lifecycle mapping use the default metadata,</li>
 * <li>deletes all projects from the workspace.</li>
 * </ul>
 * If the {@code m2e.stopOnFailedTest} system property is set, the workspace is kept after a failed test and the
 * workbench stays open until the user presses the shown button, so its state can be inspected.
 *
 * @see MavenProjectTest
 */
@SuppressWarnings("restriction")
public class MavenProjectTestExtension implements BeforeEachCallback, AfterEachCallback, TestWatcher {

  static final boolean STOP_ON_FAILED_TEST = Boolean.getBoolean("m2e.stopOnFailedTest");

  private static final Namespace NAMESPACE = Namespace.create(MavenProjectTestExtension.class);

  private static final String OLD_USER_SETTINGS_FILE = "oldUserSettingsFile";

  @Override
  public void beforeEach(ExtensionContext context) throws Exception {
    monitor.setCanceled(false);
    IMavenConfiguration mavenConfiguration = MavenPlugin.getMavenConfiguration();
    setAutoBuilding(false);
    setAutomaticallyUpdateConfiguration(false);

    // lets not assume we've got subversion in the target platform
    Hashtable<String, String> options = JavaCore.getOptions();
    options.put(JavaCore.CORE_JAVA_BUILD_RESOURCE_COPY_FILTER, ".svn/");
    JavaCore.setOptions(options);

    MavenPluginActivator.getDefault().getProjectManagerRefreshJob().sleep();
    ((BuildPathManager) MavenJdtPlugin.getDefault().getBuildpathManager()).getDownloadSourcesJob().sleep();

    // Store.put rejects null, so an unset user settings file is kept as an empty string
    String oldUserSettingsFile = mavenConfiguration.getUserSettingsFile();
    context.getStore(NAMESPACE).put(OLD_USER_SETTINGS_FILE, oldUserSettingsFile == null ? "" : oldUserSettingsFile);
    File settings = new File("settings.xml").getCanonicalFile();
    if(settings.canRead()) {
      mavenConfiguration.setUserSettingsFile(settings.getAbsolutePath());
    }

    assertNotNull(MavenPlugin.getMaven().getLocalRepository(), "Cannot determine local repository path");

    // make sure all tests use default metadata by default
    LifecycleMappingFactory.setUseDefaultLifecycleMappingMetadataSource(true);
    LifecycleMappingFactory.setDefaultLifecycleMappingMetadataSource(null);

    WorkspaceHelpers.cleanWorkspace();

    // Create .mvn folder to prevent Maven launches in tests from using the .mvn folder of this git repo.
    // Otherwise MavenLaunchDelegate.findMavenProjectBasedir() find this git repos .mvn folder and its content would interfer with the tests.
    Files.createDirectories(Path.of(ResourcesPlugin.getWorkspace().getRoot().getLocationURI()).resolve(".mvn"));

    FilexWagon.reset();
    HttxWagon.reset();
    driveEvents();
  }

  @Override
  public void afterEach(ExtensionContext context) throws Exception {
    waitForJobsToComplete();
    driveEvents();
    if(!STOP_ON_FAILED_TEST) {
      closeAllEditors();
      WorkspaceHelpers.cleanWorkspace();
    }

    // Restore the user settings file location
    String oldUserSettingsFile = context.getStore(NAMESPACE).get(OLD_USER_SETTINGS_FILE, String.class);
    if(oldUserSettingsFile != null) {
      MavenPlugin.getMavenConfiguration()
          .setUserSettingsFile(oldUserSettingsFile.isEmpty() ? null : oldUserSettingsFile);
    }

    MavenPluginActivator.getDefault().getProjectManagerRefreshJob().wakeUp();
    setAutoBuilding(false);
    setAutomaticallyUpdateConfiguration(false);
    FilexWagon.reset();
    HttxWagon.reset();
  }

  /**
   * Closes the editors a test left open, without saving them. Otherwise an editor whose file
   * {@link WorkspaceHelpers#cleanWorkspace()} deletes opens a modal "file changed" dialog the next time it is
   * activated, and that dialog blocks the UI thread, and so every later test, until the test run times out.
   */
  private static void closeAllEditors() {
    if(!PlatformUI.isWorkbenchRunning()) {
      return;
    }
    Display.getDefault().syncExec(() -> {
      for(IWorkbenchWindow window : PlatformUI.getWorkbench().getWorkbenchWindows()) {
        for(IWorkbenchPage page : window.getPages()) {
          page.closeAllEditors(false);
        }
      }
    });
  }

  @Override
  public void testFailed(ExtensionContext context, Throwable cause) {
    if(STOP_ON_FAILED_TEST) {
      AtomicBoolean wait = new AtomicBoolean(true);
      Shell shell = new Shell(Display.getCurrent());
      shell.setLayout(new FillLayout());
      Button button = new Button(shell, SWT.PUSH);
      button.setText("Shutdown test");

      SelectionListener.widgetSelectedAdapter(ev -> wait.set(false));
      shell.setVisible(true);
      shell.pack();
      while(wait.get() && !shell.isDisposed()) {
        driveEvents();
        Display.getCurrent().sleep();
      }
    }
  }
}
