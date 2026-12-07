package com.lab.core.unit;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ScaffoldSanityTest {

  @Test
  void shouldPassBasicSanityCheck() {
    assertThat("multibranch-core-lab").isNotBlank();
  }
}
