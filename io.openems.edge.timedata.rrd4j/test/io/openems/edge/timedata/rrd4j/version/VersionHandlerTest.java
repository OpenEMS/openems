package io.openems.edge.timedata.rrd4j.version;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class VersionHandlerTest {

	private VersionHandler versionHandler;

	private Version1 version1;
	private Version2 version2;
	private Version3 version3;

	@BeforeEach
	void setUp() {
		this.versionHandler = new VersionHandler();
		this.version1 = new Version1(VersionTest.createDummyVersionComponentContext(1));
		this.version2 = Version3Test.createDummyVersion2();
		this.version3 = Version3Test.createDummyVersion3();
		this.versionHandler.bindVersion(this.version1);
		this.versionHandler.bindVersion(this.version3);
		this.versionHandler.bindVersion(this.version2);
	}

	@Test
	void testGetLatestVersion() {
		assertEquals(this.version3, this.versionHandler.getLatestVersion());
	}

	@Test
	void testGetLatestVersionNumber() {
		assertEquals(this.version3.getVersion(), this.versionHandler.getLatestVersionNumber());
	}

}
