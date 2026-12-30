package com.test;

public class PlainConsumerMain {
  public static void main(String[] args) {
    // Maven rejects this: a plain dependency never exposes test classes. Must be an error in the IDE too.
    System.out.println(TestUtil.getTestMessage());
  }
}
