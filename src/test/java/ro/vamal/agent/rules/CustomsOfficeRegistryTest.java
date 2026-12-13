package ro.vamal.agent.rules;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CustomsOfficeRegistryTest {

    private static final Path RES = Path.of("src/test/resources/registru");

    @Test
    void citesteXmlColCuDataItem() throws Exception {
        CustomsOfficeRegistry r = CustomsOfficeRegistry.load(RES.resolve("col-dataitem.xml"));
        assertEquals(3, r.size());
        assertEquals(Optional.of("Birou Vamal de Interior Oradea"), r.nameOf("ro000100"));
        assertEquals(Optional.of("Ártánd & Co"), r.nameOf("HU123456"));
        assertEquals(Optional.of(""), r.nameOf("RS000200"));
        assertFalse(r.contains("RO000999"), "ReferenceNumberMainOffice nu e un birou separat");
    }

    @Test
    void citesteXmlColCuElemente() throws Exception {
        CustomsOfficeRegistry r = CustomsOfficeRegistry.load(RES.resolve("col-elemente.xml"));
        assertEquals(Optional.of("Zollamt München"), r.nameOf("DE004502"));
        assertEquals(Optional.of("Zollamt Wien"), r.nameOf("AT100000"));
    }

    @Test
    void citesteCsvSimplu() {
        CustomsOfficeRegistry r = CustomsOfficeRegistry.parse("# comentariu\nRO000100;Oradea\nro 000200 ; Borș\nINVALID;x\n");
        assertEquals(2, r.size());
        assertEquals(Optional.of("Borș"), r.nameOf("RO000200"));
    }

    @Test
    void citesteCsvCuAntet() {
        CustomsOfficeRegistry r = CustomsOfficeRegistry.parse(
                "﻿\"Country\",\"Usual Name\",\"Reference Number\"\n\"RO\",\"Oradea\",\"RO000100\"\n\"DE\",\"Budapest\",\"DE000300\"\n");
        assertEquals(2, r.size());
        assertEquals(Optional.of("Oradea"), r.nameOf("RO000100"));
        assertTrue(r.contains("DE000300"));
    }

    @Test
    void conversiaInCsvSeRecitesteLaFel(@TempDir Path tmp) throws Exception {
        CustomsOfficeRegistry r = CustomsOfficeRegistry.load(RES.resolve("col-dataitem.xml"));
        Path csv = tmp.resolve("birouri.csv");
        r.writeCsv(csv);
        CustomsOfficeRegistry back = CustomsOfficeRegistry.load(csv);
        assertEquals(r.size(), back.size());
        assertEquals(r.nameOf("HU123456"), back.nameOf("HU123456"));
        assertTrue(Files.readString(csv).startsWith("# Registru"));
    }

    @Test
    void fisierFaraCoduriDaRegistruGol() {
        assertTrue(CustomsOfficeRegistry.parse("<a><b>nimic</b></a>").isEmpty());
        assertTrue(CustomsOfficeRegistry.parse("doar text\n").isEmpty());
    }

    @Test
    void listaOficialaInclusaEsteCompletaDacaExista() {
        CustomsOfficeRegistry r = CustomsOfficeRegistry.bundled();
        if (CustomsOfficeRegistry.class.getResource(CustomsOfficeRegistry.BUNDLED_RESOURCE) == null) return;
        assertTrue(r.size() > 1000, "lista COL inclusă are doar " + r.size() + " birouri");
        assertTrue(r.contains("ROCJ6570"), "lista COL inclusă nu conține ROCJ6570 (Bihor)");
    }
}
