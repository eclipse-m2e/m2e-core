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

import java.util.concurrent.atomic.AtomicBoolean;

import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.swt.widgets.Display;


/**
 * Static helpers for tests that work with Maven projects in the workspace.
 */
public final class MavenProjectHelpers {

  /**
   * A progress monitor that processes pending UI events whenever it is notified of progress.
   */
  public static final IProgressMonitor monitor = new IProgressMonitor() {

    private final AtomicBoolean canceled = new AtomicBoolean();

    @Override
    public void beginTask(String name, int totalWork) {
      driveEvents();
    }

    @Override
    public void done() {
      driveEvents();
    }

    @Override
    public void internalWorked(double work) {
      driveEvents();
    }

    @Override
    public boolean isCanceled() {
      return canceled.get();
    }

    @Override
    public void setCanceled(boolean value) {
      canceled.set(value);
    }

    @Override
    public void setTaskName(String name) {
      driveEvents();
    }

    @Override
    public void subTask(String name) {
      driveEvents();
    }

    @Override
    public void worked(int work) {
      driveEvents();
    }
  };

  private MavenProjectHelpers() {
  }

  /**
   * Waits until the build and the other jobs m2e tests care about are done.
   */
  public static void waitForJobsToComplete() throws InterruptedException, CoreException {
    JobHelpers.waitForJobsToComplete(monitor);
  }

  /**
   * Processes all pending events if called from the UI thread.
   */
  public static void driveEvents() {
    Display current = Display.getCurrent();
    if(current != null) {
      while(current.readAndDispatch()) {
        //process all events...
      }
    }
  }
}
