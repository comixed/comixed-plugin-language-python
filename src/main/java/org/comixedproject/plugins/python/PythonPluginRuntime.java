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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.extern.log4j.Log4j2;
import org.comixedproject.model.plugin.LibraryPlugin;
import org.comixedproject.model.plugin.LibraryPluginProperty;
import org.comixedproject.model.plugin.PluginType;
import org.comixedproject.plugins.AbstractPluginRuntime;
import org.python.core.Py;
import org.python.core.PyObject;
import org.python.util.PythonInterpreter;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * <code>PythonPluginRuntime</code> provides a runtime environment that loads and executes a Python
 * plugin.
 *
 * @author Darryl L. Pierce
 */
@Component
@Scope(value = ConfigurableBeanFactory.SCOPE_PROTOTYPE)
@Log4j2
public class PythonPluginRuntime extends AbstractPluginRuntime {
  @Override
  public String getName(final String filename) {
    try (final PythonInterpreter interpreter = doCreatePluginInterpreter(filename)) {
      log.trace("Loading plugin properties: {}", filename);
      final PyObject result = interpreter.get("plugin_name");
      return (String) result.__call__().__tojava__(String.class);
    } catch (Exception error) {
      log.error("Failed to load plugin properties", error);
      return "";
    }
  }

  @Override
  public String getVersion(final String filename) {
    return PluginVersion.VERSION;
  }

  @Override
  public PluginType getPluginType(final String filename) {
    try (final PythonInterpreter interpreter = doCreatePluginInterpreter(filename)) {
      log.trace("Loading plugin properties: {}", filename);
      final PyObject result = interpreter.get("plugin_type");
      return (PluginType) result.__call__().__tojava__(PluginType.class);
    } catch (Exception error) {
      log.error("Failed to load plugin properties", error);
      return PluginType.Undefined;
    }
  }

  @Override
  @SuppressWarnings("unchecked")
  public List<LibraryPluginProperty> getProperties(final String filename) {
    try (final PythonInterpreter interpreter = doCreatePluginInterpreter(filename)) {
      log.trace("Loading plugin properties: {}", filename);
      final PyObject result = interpreter.get("plugin_properties");
      final Object properties = result.__call__().__tojava__(List.class);

      if (properties instanceof List<?>) {
        return (List<LibraryPluginProperty>) properties;
      }

      log.error("Python plugin returned an invalid plugin properties value: {}", filename);
      return new ArrayList<>();
    } catch (Exception error) {
      log.error("Failed to load plugin properties", error);
      return new ArrayList<>();
    }
  }

  @Override
  public void execute(final LibraryPlugin libraryPlugin, final Long comicBookId) {
    try (final PythonInterpreter interpreter =
        doCreatePluginInterpreter(libraryPlugin.getFilename())) {
      log.trace("Executing libraryPlugin: {}", libraryPlugin.getName());

      final PyObject execute = interpreter.get("execute");
      execute.__call__(Py.java2py(comicBookId));
    } catch (Exception error) {
      log.error("Failed to execute libraryPlugin", error);
    }
  }

  @Override
  public void execute(final LibraryPlugin libraryPlugin, final Set<Long> comicBookIds) {
    try (final PythonInterpreter interpreter =
        doCreatePluginInterpreter(libraryPlugin.getFilename())) {
      log.trace("Executing libraryPlugin: {}", libraryPlugin.getName());

      final PyObject execute = interpreter.get("execute");
      execute.__call__(Py.java2py(comicBookIds));
    } catch (Exception error) {
      log.error("Failed to execute libraryPlugin", error);
    }
  }

  private PythonInterpreter doCreatePluginInterpreter(final String filename) {
    log.trace("Creating plugin runtime interpreter");
    final PythonInterpreter interpreter = new PythonInterpreter();

    try {
      final Map<String, Object> properties = this.getProperties();
      properties.forEach((name, value) -> interpreter.set(name, value));

      interpreter.execfile(filename);
      return interpreter;
    } catch (Exception error) {
      interpreter.close();
      throw new IllegalStateException("Failed to load Python plugin: " + filename, error);
    }
  }
}
