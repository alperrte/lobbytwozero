package com.ltz.hardware.infrastructure.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
  * Zamanlanmış görevleri açar: süresi dolan silme çitleri, hız sınırı pencereleri ve senkronizasyon
  * makbuzları bu yolla temizlenir.
 */
@Configuration
@EnableScheduling
public class HardwareSchedulingConfiguration { }
