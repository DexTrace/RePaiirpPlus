package com.antik.DexPatcher.MethodT;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.jf.dexlib2.Opcode;
import org.jf.dexlib2.iface.ExceptionHandler;
import org.jf.dexlib2.iface.Method;
import org.jf.dexlib2.iface.TryBlock;
import org.jf.dexlib2.iface.debug.DebugItem;
import org.jf.dexlib2.iface.instruction.Instruction;
import org.jf.dexlib2.immutable.ImmutableMethod;
import org.jf.dexlib2.immutable.ImmutableMethodImplementation;
import org.jf.dexlib2.immutable.instruction.ImmutableInstruction10x;
import org.jf.dexlib2.immutable.instruction.ImmutableInstruction11n;
import org.jf.dexlib2.immutable.instruction.ImmutableInstruction11x;

/* JADX INFO: loaded from: classes3.dex */
public class patchM {
    public static Method patchMethodIfTarget(Method m) {
        List<Instruction> ins;
        String n = m.getName();
        if ("verifySignatureMatches".equals(n)) {
            System.out.println("[INFO] Bypassing verifySignatureMatches");
            List<Instruction> ins2 = Arrays.asList(new ImmutableInstruction11n(Opcode.CONST_4, 0, 1), new ImmutableInstruction11x(Opcode.RETURN, 0));
            return new ImmutableMethod(m.getDefiningClass(), n, m.getParameters(), m.getReturnType(), m.getAccessFlags(), m.getAnnotations(), m.getHiddenApiRestrictions(), new ImmutableMethodImplementation(1, ins2, (List<? extends TryBlock<? extends ExceptionHandler>>) null, (Iterable<? extends DebugItem>) null));
        }
        if ("verifyIntegrity".equals(n)) {
            System.out.println("[INFO] Bypassing " + n);
            String rt = m.getReturnType();
            if ("V".equals(rt)) {
                ins = Collections.singletonList(new ImmutableInstruction10x(Opcode.RETURN_VOID));
            } else if (rt.startsWith("L") || rt.startsWith("[")) {
                ins = Arrays.asList(new ImmutableInstruction11n(Opcode.CONST_4, 0, 0), new ImmutableInstruction11x(Opcode.RETURN_OBJECT, 0));
            } else {
                ins = Arrays.asList(new ImmutableInstruction11n(Opcode.CONST_4, 0, 1), new ImmutableInstruction11x(Opcode.RETURN, 0));
            }
            return new ImmutableMethod(m.getDefiningClass(), n, m.getParameters(), rt, m.getAccessFlags(), m.getAnnotations(), m.getHiddenApiRestrictions(), new ImmutableMethodImplementation(1, ins, (List<? extends TryBlock<? extends ExceptionHandler>>) null, (Iterable<? extends DebugItem>) null));
        }
        return m;
    }
}
