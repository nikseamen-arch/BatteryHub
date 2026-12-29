/*
 * Copyright (C) 2021-2025 LSPosed
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * Сокращено для Battery Hub: оставлены только методы и исключения, без полей и библиотек androidx.
 */

package org.lsposed.hiddenapibypass;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import sun.misc.Unsafe;

public final class HiddenApiBypass {
    private static final Unsafe unsafe;
    private static final long methodOffset, artOffset, methodsOffset, artMethodSize, artMethodBias;

    static {
        try {
            unsafe = (Unsafe) Unsafe.class.getDeclaredMethod("getUnsafe").invoke(null);
            methodOffset = unsafe.objectFieldOffset(Helper.Executable.class.getDeclaredField("artMethod"));
            artOffset = unsafe.objectFieldOffset(Helper.MethodHandle.class.getDeclaredField("artFieldOrMethod"));
            methodsOffset = unsafe.objectFieldOffset(Helper.Class.class.getDeclaredField("methods"));
            long[] rtData = readOffsetDataRT(artOffset, methodsOffset);
            artMethodSize = rtData[0];
            artMethodBias = rtData[1];
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static long[] readOffsetDataRT(long artOffset, long methodsOffset) throws ReflectiveOperationException {
        Method mA = Helper.NeverCall.class.getDeclaredMethod("a");
        Method mB = Helper.NeverCall.class.getDeclaredMethod("b");
        mA.setAccessible(true);
        mB.setAccessible(true);
        MethodHandle mhA = MethodHandles.lookup().unreflect(mA);
        MethodHandle mhB = MethodHandles.lookup().unreflect(mB);
        long aAddr = unsafe.getLong(mhA, artOffset);
        long bAddr = unsafe.getLong(mhB, artOffset);
        long aMethods = unsafe.getLong(Helper.NeverCall.class, methodsOffset);
        long artMethodSize = bAddr - aAddr;
        long artMethodBias = aAddr - aMethods - artMethodSize;

        return new long[]{artMethodSize, artMethodBias};
    }

    public static Object invoke(Class<?> clazz, Object thiz, String methodName, Object... args) throws NoSuchMethodException, InvocationTargetException, IllegalAccessException {
        if (thiz != null && !clazz.isInstance(thiz)) {
            throw new IllegalArgumentException("this object is not an instance of the given class");
        }
        Method stub = Helper.InvokeStub.class.getDeclaredMethod("invoke", Object[].class);
        stub.setAccessible(true);
        long methods = unsafe.getLong(clazz, methodsOffset);
        if (methods == 0) throw new NoSuchMethodException("Cannot find matching method");
        int numMethods = unsafe.getInt(methods);
        for (int i = 0; i < numMethods; i++) {
            long method = methods + i * artMethodSize + artMethodBias;
            unsafe.putLong(stub, methodOffset, method);
            if (methodName.equals(stub.getName())) {
                Class<?>[] params = stub.getParameterTypes();
                if (Helper.checkArgsForInvokeMethod(params, args))
                    return stub.invoke(thiz, args);
            }
        }
        throw new NoSuchMethodException("Cannot find matching method");
    }

    public static boolean setHiddenApiExemptions(String... signaturePrefixes) throws ReflectiveOperationException {
        Class<?> vm = Class.forName("dalvik.system.VMRuntime");
        Object runtime = invoke(vm, null, "getRuntime");
        invoke(vm, runtime, "setHiddenApiExemptions", (Object) signaturePrefixes);
        return true;
    }
}
