package com.marketplace.demo;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/** The seed must produce real images: a broken tile would show as a blank card in the catalogue. */
class DemoCatalogSeederTest {

    @Test
    void tileIsADecodablePng() throws Exception {
        byte[] png = DemoCatalogSeeder.tile(7);

        BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));

        assertThat(image).isNotNull();
        assertThat(image.getWidth()).isEqualTo(800);
        assertThat(image.getHeight()).isEqualTo(600);
    }

    @Test
    void differentSeedsProduceDifferentImages() throws Exception {
        BufferedImage first = ImageIO.read(new ByteArrayInputStream(DemoCatalogSeeder.tile(1)));
        BufferedImage second = ImageIO.read(new ByteArrayInputStream(DemoCatalogSeeder.tile(2)));

        assertThat(first.getRGB(10, 10)).isNotEqualTo(second.getRGB(10, 10));
    }
}
