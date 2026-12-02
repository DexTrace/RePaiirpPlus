package com.antik.DexPatcher.MethodT;

import com.google.common.collect.ImmutableList;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import org.jf.dexlib2.Opcode;
import org.jf.dexlib2.iface.ExceptionHandler;
import org.jf.dexlib2.iface.Method;
import org.jf.dexlib2.iface.MethodImplementation;
import org.jf.dexlib2.iface.TryBlock;
import org.jf.dexlib2.iface.instruction.Instruction;
import org.jf.dexlib2.iface.instruction.ReferenceInstruction;
import org.jf.dexlib2.iface.reference.MethodReference;
import org.jf.dexlib2.immutable.ImmutableExceptionHandler;
import org.jf.dexlib2.immutable.ImmutableMethod;
import org.jf.dexlib2.immutable.ImmutableMethodImplementation;
import org.jf.dexlib2.immutable.ImmutableTryBlock;
import org.jf.dexlib2.immutable.instruction.ImmutableInstruction10x;
import org.jf.dexlib2.immutable.instruction.ImmutableInstruction35c;
import org.jf.dexlib2.immutable.reference.ImmutableMethodReference;

/* JADX INFO: loaded from: classes3.dex */
public class patchLaunchMethod {
    public static Method patchLaunchMethod(Method m) {
        MethodImplementation im = m.getImplementation();
        if (im != null) {
            List<Instruction> o_ins = new ArrayList<>();
            for (Instruction i : im.getInstructions()) {
                o_ins.add(i);
            }
            List<Instruction> n_ins = new ArrayList<>();
            int p_off = -1;
            int c_off = 0;
            for (int i2 = 0; i2 < o_ins.size(); i2++) {
                Instruction inst = o_ins.get(i2);
                int u = inst.getCodeUnits();
                if (inst.getOpcode() == Opcode.GOTO || inst.getOpcode() == Opcode.GOTO_16 || inst.getOpcode() == Opcode.GOTO_32) {
                    n_ins.add(new ImmutableInstruction10x(Opcode.RETURN_VOID));
                } else {
                    n_ins.add(inst);
                    if (inst instanceof ReferenceInstruction) {
                        ReferenceInstruction r_i = (ReferenceInstruction) inst;
                        if (r_i.getReference() instanceof MethodReference) {
                            MethodReference m_r = (MethodReference) r_i.getReference();
                            if ("Lcom/pairip/VMRunner;".equals(m_r.getDefiningClass()) && "invoke".equals(m_r.getName())) {
                                boolean a_p = false;
                                if (i2 + 1 < o_ins.size()) {
                                    Instruction nx = o_ins.get(i2 + 1);
                                    if (nx instanceof ReferenceInstruction) {
                                        ReferenceInstruction n_r = (ReferenceInstruction) nx;
                                        if (n_r.getReference() instanceof MethodReference) {
                                            MethodReference n_m = (MethodReference) n_r.getReference();
                                            if ("pairip".equals(n_m.getName())) {
                                                a_p = true;
                                            }
                                        }
                                    }
                                }
                                if (!a_p) {
                                    p_off = c_off + u;
                                    n_ins.add(new ImmutableInstruction35c(Opcode.INVOKE_STATIC, 0, 0, 0, 0, 0, 0, new ImmutableMethodReference("Lcom/pairip/StartupLauncher;", "pairip", (ImmutableList<String>) null, "V")));
                                }
                            }
                        }
                    }
                }
                c_off += u;
            }
            if (p_off != -1) {
                List<? extends TryBlock<? extends ExceptionHandler>> o_tbs = im.getTryBlocks();
                List<ImmutableTryBlock> n_tbs = new ArrayList<>();
                for (TryBlock<? extends ExceptionHandler> t : o_tbs) {
                    int s = t.getStartCodeAddress();
                    int c = t.getCodeUnitCount();
                    int e = s + c;
                    List<ImmutableExceptionHandler> h = new ArrayList<>();
                    Iterator it = t.getExceptionHandlers().iterator();
                    while (it.hasNext()) {
                        ExceptionHandler ha = (ExceptionHandler) it.next();
                        int h_a = ha.getHandlerCodeAddress();
                        if (h_a >= p_off) {
                            h.add(new ImmutableExceptionHandler(ha.getExceptionType(), h_a + 3));
                        } else {
                            h.add(ImmutableExceptionHandler.of(ha));
                        }
                    }
                    if (s < p_off && e >= p_off) {
                        n_tbs.add(new ImmutableTryBlock(s, c + 3, h));
                    } else if (s >= p_off) {
                        n_tbs.add(new ImmutableTryBlock(s + 3, c, h));
                    } else {
                        n_tbs.add(new ImmutableTryBlock(s, c, h));
                    }
                }
                return new ImmutableMethod(m.getDefiningClass(), m.getName(), m.getParameters(), m.getReturnType(), m.getAccessFlags(), m.getAnnotations(), m.getHiddenApiRestrictions(), new ImmutableMethodImplementation(im.getRegisterCount(), n_ins, n_tbs, im.getDebugItems()));
            }
            return m;
        }
        return m;
    }
}
