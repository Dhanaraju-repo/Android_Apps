package com.example

import com.example.model.DynamicThemeColorField
import com.example.model.DynamicThemeConfigModel
import org.junit.Assert.assertEquals
import org.junit.Test

class DynamicThemeColorFieldTest {
    @Test
    fun everyEditableColorHasAnIndependentModelField() {
        val expected = DynamicThemeColorField.entries.mapIndexed { index, field ->
            field to "#%06X".format(index + 1)
        }.toMap()
        val updated = expected.entries.fold(DynamicThemeConfigModel()) { config, (field, hex) ->
            field.write(config, hex)
        }

        expected.forEach { (field, hex) ->
            assertEquals(field.name, hex, field.read(updated))
        }
    }
}
