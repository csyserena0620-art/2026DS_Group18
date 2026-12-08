package com.group18.band.crawler;

import org.junit.jupiter.api.Test;

import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TagStackTest {

    @Test
    void growsAndReturnsTagsInLastInFirstOutOrder() {
        TagStack stack = new TagStack();
        assertThrows(NoSuchElementException.class, stack::pop);
        assertThrows(NoSuchElementException.class, stack::peek);
        for (int index = 0; index < 100; index++) {
            stack.push("tag" + index);
        }
        assertEquals("tag99", stack.peek());
        assertEquals(100, stack.size());
        for (int index = 99; index >= 0; index--) {
            assertEquals("tag" + index, stack.pop());
        }
        assertTrue(stack.isEmpty());
    }

    @Test
    void acceptsNestedTagsWithDifferentCase() {
        assertTrue(TagStack.isValid("<DIV data-value='> 是文字'><b><i>樂團</i></B></div>"));
    }

    @Test
    void rejectsCrossingTagsAndMissingEndTags() {
        assertFalse(TagStack.isValid("<b><i></b></i>"));
        assertFalse(TagStack.isValid("<div><b>樂團"));
        assertFalse(TagStack.isValid("</b>"));
    }

    @Test
    void skipsVoidAndSelfClosingTagsCommentsAndDoctype() {
        assertTrue(TagStack.isValid("""
                <!DoCtYpE html><div><!-- <b> 註解
                </i> --><AREA><base><BR><col><embed><hr><img><input><link><meta>
                <source><track><wbr><custom/></div>
                """));
    }

    @Test
    void skipsMarkupInScriptAndTitleText() {
        assertTrue(TagStack.isValid("""
                <title>&lt;a&gt; 樂團</title><script>const value = '<b>';</script>
                """));
        assertFalse(TagStack.isValid("<script>const value = '<b>';"));
    }
}
