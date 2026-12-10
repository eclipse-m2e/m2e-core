/*******************************************************************************
 * Copyright (c) 2008-2026 Sonatype, Inc.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *      Sonatype, Inc. - initial API and implementation
 *******************************************************************************/

package org.eclipse.m2e.tests.common;

import java.lang.management.LockInfo;
import java.lang.management.ManagementFactory;
import java.lang.management.MonitorInfo;
import java.lang.management.ThreadInfo;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import org.junit.jupiter.api.Assertions;

import org.eclipse.core.resources.IWorkspace;
import org.eclipse.core.resources.IWorkspaceRunnable;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.resources.WorkspaceJob;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.core.runtime.IStatus;
import org.eclipse.core.runtime.NullProgressMonitor;
import org.eclipse.core.runtime.jobs.IJobManager;
import org.eclipse.core.runtime.jobs.Job;
import org.eclipse.debug.core.DebugPlugin;
import org.eclipse.debug.core.ILaunch;

import org.eclipse.m2e.core.internal.embedder.MavenExecutionContext;
import org.eclipse.m2e.core.internal.jobs.IBackgroundProcessingQueue;


@SuppressWarnings("restriction")
public class JobHelpers {

  private static final int POLLING_DELAY = 10;

  public static void waitForJobsToComplete() {
    try {
      waitForJobsToComplete(new NullProgressMonitor());
    } catch(Exception ex) {
      throw new IllegalStateException(ex);
    }
  }

  public static void waitForJobsToComplete(IProgressMonitor monitor) throws InterruptedException, CoreException {
    waitForJobsToComplete(60_000, monitor);
  }

  public static void waitForJobsToComplete(int buildTimeoutMilliseconds, IProgressMonitor monitor)
      throws InterruptedException, CoreException {
    waitForBuildJobs(buildTimeoutMilliseconds);

    /*
     * First, make sure refresh job gets all resource change events
     *
     * Resource change events are delivered after WorkspaceJob#runInWorkspace returns
     * and during IWorkspace#run. Each change notification is delivered by
     * only one thread/job, so we make sure no other workspaceJob is running then
     * call IWorkspace#run from this thread.
     *
     * Unfortunately, this does not catch other jobs and threads that call IWorkspace#run
     * so we have to hard-code workarounds
     *
     * See http://www.eclipse.org/articles/Article-Resource-deltas/resource-deltas.html
     */
    IWorkspace workspace = ResourcesPlugin.getWorkspace();
    IJobManager jobManager = Job.getJobManager();
    jobManager.suspend();
    try {
      Job[] jobs = jobManager.find(null);
      for(Job job : jobs) {
        if(job instanceof WorkspaceJob || job.getClass().getName().endsWith("JREUpdateJob")) {
          job.join();
        }
      }
      workspace.run((IWorkspaceRunnable) monitor1 -> {
      }, workspace.getRoot(), 0, monitor);

      // Now we flush all background processing queues
      boolean processed = flushProcessingQueues(jobManager, monitor);
      for(int i = 0; i < 10 && processed; i++ ) {
        processed = flushProcessingQueues(jobManager, monitor);
        try {
          Thread.sleep(10);
        } catch(InterruptedException e) {
        }
      }

      Assertions.assertFalse(processed,
          "Could not flush background processing queues: " + getProcessingQueues(jobManager));
    } finally {
      jobManager.resume();
    }

  }

  private static boolean flushProcessingQueues(IJobManager jobManager, IProgressMonitor monitor)
      throws InterruptedException, CoreException {
    boolean processed = false;
    for(IBackgroundProcessingQueue queue : getProcessingQueues(jobManager)) {
      queue.join();
      if(!queue.isEmpty()) {
        Deque<MavenExecutionContext> context = MavenExecutionContext.suspend();
        try {
          IStatus status = queue.run(monitor);
          if(!status.isOK()) {
            throw new CoreException(status);
          }
          processed = true;
        } finally {
          MavenExecutionContext.resume(context);
        }
      }
      if(queue.isEmpty()) {
        queue.cancel();
      }
    }
    return processed;
  }

  private static List<IBackgroundProcessingQueue> getProcessingQueues(IJobManager jobManager) {
    ArrayList<IBackgroundProcessingQueue> queues = new ArrayList<>();
    for(Job job : jobManager.find(null)) {
      if(job instanceof IBackgroundProcessingQueue) {
        queues.add((IBackgroundProcessingQueue) job);
      }
    }
    return queues;
  }

  private static void waitForBuildJobs(int timeOutMilliseconds) {
    waitForJobs(BuildJobMatcher.INSTANCE, timeOutMilliseconds);
  }

  public static void waitForJobs(IJobMatcher matcher, int maxWaitMillis) {
    final long limit = System.currentTimeMillis() + maxWaitMillis;
    while(true) {
      Job job = getJob(matcher);
      if(job == null) {
        return;
      }
      if(System.currentTimeMillis() > limit) {
        Assertions.fail("Timeout while waiting for completion of job: " + job + "\n" + describeJobsAndThreads());
      }
      job.wakeUp();
      try {
        Thread.sleep(POLLING_DELAY);
      } catch(InterruptedException e) {
        // ignore and keep waiting
      }
    }
  }

  /**
   * Describes all jobs and the stacks of all threads, with the locks they hold and wait for, to find out what keeps
   * a job from completing.
   */
  private static String describeJobsAndThreads() {
    StringBuilder sb = new StringBuilder("Jobs:\n");
    for(Job job : Job.getJobManager().find(null)) {
      Thread thread = job.getThread();
      sb.append("  ").append(job).append(" ").append(job.getClass().getName()).append(" state=")
          .append(jobState(job.getState())).append(" rule=").append(job.getRule());
      if(thread != null) {
        sb.append(" thread=\"").append(thread.getName()).append('"');
      }
      sb.append('\n');
    }
    sb.append("Threads:\n");
    for(ThreadInfo info : ManagementFactory.getThreadMXBean().dumpAllThreads(true, true)) {
      sb.append("  \"").append(info.getThreadName()).append("\" ").append(info.getThreadState());
      if(info.getLockName() != null) {
        sb.append(" on ").append(info.getLockName());
      }
      if(info.getLockOwnerName() != null) {
        sb.append(" owned by \"").append(info.getLockOwnerName()).append('"');
      }
      sb.append('\n');
      StackTraceElement[] stack = info.getStackTrace();
      for(int i = 0; i < stack.length; i++ ) {
        sb.append("    at ").append(stack[i]).append('\n');
        for(MonitorInfo monitor : info.getLockedMonitors()) {
          if(monitor.getLockedStackDepth() == i) {
            sb.append("    - locked ").append(monitor).append('\n');
          }
        }
      }
      for(LockInfo lock : info.getLockedSynchronizers()) {
        sb.append("    - locked ").append(lock).append('\n');
      }
    }
    return sb.toString();
  }

  private static String jobState(int state) {
    return switch(state) {
      case Job.RUNNING -> "RUNNING";
      case Job.WAITING -> "WAITING";
      case Job.SLEEPING -> "SLEEPING";
      case Job.NONE -> "NONE";
      default -> String.valueOf(state);
    };
  }

  private static Job getJob(IJobMatcher matcher) {
    Job[] jobs = Job.getJobManager().find(null);
    for(Job job : jobs) {
      if(matcher.matches(job)) {
        return job;
      }
    }
    return null;
  }

  public static void waitForLaunchesToComplete(int maxWaitMillis) {
    // wait for any jobs that actually start the launch
    waitForJobs(LaunchJobMatcher.INSTANCE, maxWaitMillis);

    // wait for the launches themselves
    final long limit = System.currentTimeMillis() + maxWaitMillis;
    while(true) {
      ILaunch launch = getActiveLaunch();
      if(launch == null) {
        return;
      }
      boolean timeout = System.currentTimeMillis() > limit;
      Assertions.assertFalse(timeout,
          "Timeout while waiting for completion of launch: " + launch.getLaunchConfiguration());
      try {
        Thread.sleep(POLLING_DELAY);
      } catch(InterruptedException e) {
        // ignore and keep waiting
      }
    }
  }

  private static ILaunch getActiveLaunch() {
    ILaunch[] launches = DebugPlugin.getDefault().getLaunchManager().getLaunches();
    if(launches != null) {
      for(ILaunch launch : launches) {
        if(!launch.isTerminated()) {
          return launch;
        }
      }
    }
    return null;
  }

  public interface IJobMatcher {

    boolean matches(Job job);

  }

  static class LaunchJobMatcher implements IJobMatcher {

    public static final IJobMatcher INSTANCE = new LaunchJobMatcher();

    public boolean matches(Job job) {
      return job.getClass().getName().matches("(.*\\.DebugUIPlugin.*)");
    }

  }

  static class BuildJobMatcher implements IJobMatcher {

    public static final IJobMatcher INSTANCE = new BuildJobMatcher();

    public boolean matches(Job job) {
      // ValidateProjectEncoding is an InternalWorkspaceJob, not a WorkspaceJob. It adds or removes
      // the missing encoding marker after the charset of an imported project is set.
      return (job instanceof WorkspaceJob) || job.getClass().getName().matches("(.*\\.AutoBuild.*)")
          || job.getClass().getName().endsWith("JREUpdateJob")
          || job.getClass().getName().endsWith("ValidateProjectEncoding");
    }

  }

}
