package com.antik.DexPatcher.PairipMethodMake;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.jf.dexlib2.HiddenApiRestriction;
import org.jf.dexlib2.Opcode;
import org.jf.dexlib2.iface.ExceptionHandler;
import org.jf.dexlib2.iface.Method;
import org.jf.dexlib2.iface.TryBlock;
import org.jf.dexlib2.iface.debug.DebugItem;
import org.jf.dexlib2.iface.instruction.Instruction;
import org.jf.dexlib2.immutable.ImmutableAnnotation;
import org.jf.dexlib2.immutable.ImmutableMethod;
import org.jf.dexlib2.immutable.ImmutableMethodImplementation;
import org.jf.dexlib2.immutable.ImmutableMethodParameter;
import org.jf.dexlib2.immutable.instruction.ImmutableInstruction10x;
import org.jf.dexlib2.immutable.instruction.ImmutableInstruction21c;
import org.jf.dexlib2.immutable.instruction.ImmutableInstruction35c;
import org.jf.dexlib2.immutable.reference.ImmutableMethodReference;
import org.jf.dexlib2.immutable.reference.ImmutableTypeReference;

/* JADX INFO: loaded from: classes3.dex */
public class CMethod {
    public static Method createPairipMethod(String dc, List<String> j_ts) {
        List<Instruction> ins = new ArrayList<>();
        for (String t : j_ts) {
            ins.add(new ImmutableInstruction21c(Opcode.CONST_CLASS, 0, new ImmutableTypeReference(t)));
            ins.add(new ImmutableInstruction35c(Opcode.INVOKE_STATIC, 1, 0, 0, 0, 0, 0, new ImmutableMethodReference("Lcom/pairip/PairipLog;", "put", Collections.singletonList("Ljava/lang/Class;"), "V")));
        }
        ins.add(new ImmutableInstruction10x(Opcode.RETURN_VOID));
        return new ImmutableMethod(dc, "pairip", (ImmutableList<? extends ImmutableMethodParameter>) null, "V", 8, (ImmutableSet<? extends ImmutableAnnotation>) null, (ImmutableSet<HiddenApiRestriction>) null, new ImmutableMethodImplementation(1, ins, (List<? extends TryBlock<? extends ExceptionHandler>>) null, (Iterable<? extends DebugItem>) null));
    }
}
