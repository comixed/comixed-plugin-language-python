/*
 * ComiXed - A digital comic book library management application.
 * Copyright (C) 2026, The ComiXed Project
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses>
 */

package org.comixedproject.plugins.python;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Set;
import org.comixedproject.model.plugin.LibraryPlugin;
import org.comixedproject.model.plugin.LibraryPluginProperty;
import org.comixedproject.model.plugin.PluginType;
import org.comixedproject.plugins.PluginRuntime;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class PythonPluginRuntimeTest {
  private static final String TEST_GOOD_PLUGIN = "src/test/resources/good.cxplugin";
  private static final String TEST_BROKEN_PLUGIN = "src/test/resources/broken.cxplugin";
  private static final String TEST_PLUGIN_NAME = "Good Plugin";
  private static final String TEST_PROPERTY_NAME_1 = "test_property_1";
  private static final Integer TEST_PROPERTY_1_LENGTH = 32;
  private static final String TEST_PROPERTY_NAME_2 = "test_property_2";
  private static final Integer TEST_PROPERTY_2_LENGTH = 64;
  private static final Long TEST_COMIC_BOOK_ID = 717L;
  private static final String TEST_SINGLE_RESULT_PROPERTY = "comixed.python.single";
  private static final String TEST_LIST_RESULT_PROPERTY = "comixed.python.list";
  private static final String TEST_CONFIGURED_PROPERTY = "comixed.python.configured";

  private final PythonPluginRuntime runner = new PythonPluginRuntime();

  @AfterEach
  void tearDown() {
    System.clearProperty(TEST_SINGLE_RESULT_PROPERTY);
    System.clearProperty(TEST_LIST_RESULT_PROPERTY);
    System.clearProperty(TEST_CONFIGURED_PROPERTY);
  }

  @Test
  void getName() {
    final String result = runner.getName(TEST_GOOD_PLUGIN);

    assertEquals(TEST_PLUGIN_NAME, result);
  }

  @Test
  void getName_badScript() {
    final String result = runner.getName(TEST_BROKEN_PLUGIN);

    assertEquals("", result);
  }

  @Test
  void getName_missingPlugin() {
    final String result = runner.getName(TEST_BROKEN_PLUGIN.substring(1));

    assertEquals("", result);
  }

  @Test
  void getVersion() {
    final String result = runner.getVersion(TEST_GOOD_PLUGIN);

    assertEquals(PluginVersion.VERSION, result);
  }

  @Test
  void getPluginType() {
    final PluginType result = runner.getPluginType(TEST_GOOD_PLUGIN);

    assertSame(PluginType.Single, result);
  }

  @Test
  void getPluginType_badScript() {
    final PluginType result = runner.getPluginType(TEST_BROKEN_PLUGIN);

    assertSame(PluginType.Undefined, result);
  }

  @Test
  void getPluginType_missingPlugin() {
    final PluginType result = runner.getPluginType(TEST_BROKEN_PLUGIN.substring(1));

    assertSame(PluginType.Undefined, result);
  }

  @Test
  void getProperties() {
    final List<LibraryPluginProperty> result = runner.getProperties(TEST_GOOD_PLUGIN);

    assertNotNull(result);
    assertEquals(2, result.size());

    final LibraryPluginProperty property1 =
        result.stream()
            .filter(property -> TEST_PROPERTY_NAME_1.equals(property.getName()))
            .findFirst()
            .orElseThrow();

    assertEquals(TEST_PROPERTY_1_LENGTH, property1.getLength());
    assertFalse(property1.getRequired());

    final LibraryPluginProperty property2 =
        result.stream()
            .filter(property -> TEST_PROPERTY_NAME_2.equals(property.getName()))
            .findFirst()
            .orElseThrow();

    assertEquals(TEST_PROPERTY_2_LENGTH, property2.getLength());
    assertTrue(property2.getRequired());
  }

  @Test
  void getProperties_badScript() {
    final List<LibraryPluginProperty> result = runner.getProperties(TEST_BROKEN_PLUGIN);

    assertNotNull(result);
    assertTrue(result.isEmpty());
  }

  @Test
  void getProperties_missingPlugin() {
    final List<LibraryPluginProperty> result =
        runner.getProperties(TEST_BROKEN_PLUGIN.substring(1));

    assertNotNull(result);
    assertTrue(result.isEmpty());
  }

  @Test
  void execute_single() {
    final LibraryPlugin libraryPlugin = createLibraryPlugin(TEST_GOOD_PLUGIN);

    runner.addProperty("configured_value", "configured by Java");
    runner.execute(libraryPlugin, TEST_COMIC_BOOK_ID);

    assertEquals("configured by Java", System.getProperty(TEST_CONFIGURED_PROPERTY));
    assertEquals(TEST_COMIC_BOOK_ID.toString(), System.getProperty(TEST_SINGLE_RESULT_PROPERTY));
  }

  @Test
  void execute_list() {
    final LibraryPlugin libraryPlugin = createLibraryPlugin(TEST_GOOD_PLUGIN);
    final Set<Long> comicBookIds = Set.of(717L, 818L, 919L);

    runner.addProperty("configured_value", "configured by Java");
    runner.execute(libraryPlugin, comicBookIds);

    assertEquals("configured by Java", System.getProperty(TEST_CONFIGURED_PROPERTY));
    assertEquals("717,818,919", System.getProperty(TEST_LIST_RESULT_PROPERTY));
  }

  @Test
  void execute_badScript() {
    final LibraryPlugin libraryPlugin = createLibraryPlugin(TEST_BROKEN_PLUGIN);

    assertDoesNotThrow(() -> runner.execute(libraryPlugin, TEST_COMIC_BOOK_ID));
  }

  @Test
  void execute_missingScript() {
    final LibraryPlugin libraryPlugin = createLibraryPlugin(TEST_BROKEN_PLUGIN.substring(1));

    assertDoesNotThrow(() -> runner.execute(libraryPlugin, TEST_COMIC_BOOK_ID));
  }

  @Test
  void provider_getName() {
    final PythonPluginRuntimeProvider provider = new PythonPluginRuntimeProvider();

    assertEquals("python", provider.getName());
  }

  @Test
  void provider_create() {
    final PythonPluginRuntimeProvider provider = new PythonPluginRuntimeProvider();

    final PluginRuntime result = provider.create();

    assertNotNull(result);
    assertInstanceOf(PythonPluginRuntime.class, result);
  }

  @Test
  void provider_serviceRegistration() {
    final boolean found =
        java.util.ServiceLoader.load(org.comixedproject.plugins.PluginRuntimeProvider.class)
            .stream()
            .map(java.util.ServiceLoader.Provider::get)
            .anyMatch(provider -> "python".equals(provider.getName()));

    assertTrue(found);
  }

  private LibraryPlugin createLibraryPlugin(final String filename) {
    final LibraryPlugin libraryPlugin = mock(LibraryPlugin.class);
    when(libraryPlugin.getFilename()).thenReturn(filename);
    when(libraryPlugin.getName()).thenReturn(TEST_PLUGIN_NAME);
    return libraryPlugin;
  }
}
