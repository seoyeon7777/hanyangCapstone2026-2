package com.example.capstone.data;

import static org.junit.Assert.assertEquals;

import android.content.Context;

import com.example.capstone.login.LoginSession;

import org.junit.Test;

/** 키·몸무게·나이는 분석하는 동안만 메모리에 둔다 */
public class BodyInputTest {

    private final Context context = new CartStoreTest.FakeContext();

    @Test
    public void keptOnlyInMemoryAndNeverWritten() {
        BodyInput.save(context, 150f, 50f, 30f);

        assertEquals(50f, BodyInput.weight(context), 0.001f);
        assertEquals(0, AccountPrefs.survey(context).getAll().size());

        BodyInput.clear(context);
        assertEquals(-1f, BodyInput.height(context), 0.001f);
        assertEquals(-1f, BodyInput.weight(context), 0.001f);
        assertEquals(-1f, BodyInput.age(context), 0.001f);
    }

    @Test
    public void anotherAccountDoesNotSeeTheValues() {
        LoginSession.updateProfile(context, "가", "a@test.com", "");
        BodyInput.save(context, 150f, 50f, 30f);

        LoginSession.updateProfile(context, "나", "b@test.com", "");

        assertEquals(-1f, BodyInput.weight(context), 0.001f);
        BodyInput.clear(context);
    }
}
