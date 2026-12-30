package com.test;

/** Producer of a test-jar that is itself a consumer of module-a's test-jar (test scope). */
public class HTestUtil {
  public static String message() {
    return TestUtil.getTestMessage();
  }
}
