#include "native_patch_extra.h"
#include <elf.h>
#include <cstring>
#include <algorithm>
#include <string>
#include <vector>

namespace {

std::string lowerStr(std::string s){ for(char& c:s) c=(char)tolower((unsigned char)c); return s; }

int replaceAll(std::vector<uint8_t>& buf, const std::string& from, const std::string& to) {
    if (from.empty() || from.size()!=to.size() || buf.size() < from.size()) return 0;
    int n=0; const uint8_t* f=(const uint8_t*)from.data(); const uint8_t* t=(const uint8_t*)to.data();
    for (size_t i=0;i+from.size()<=buf.size();++i){
        if (std::memcmp(&buf[i], f, from.size())==0){ std::memcpy(&buf[i], t, to.size()); n++; i += from.size()-1; }
    }
    return n;
}

template<typename Ehdr, typename Phdr>
bool vaToOff(const std::vector<uint8_t>& buf, uint64_t va, size_t& off, size_t need=4){
    if (buf.size()<sizeof(Ehdr)) return false;
    auto* eh=(const Ehdr*)buf.data();
    if ((size_t)eh->e_phoff + (size_t)eh->e_phnum*sizeof(Phdr)>buf.size()) return false;
    auto* ph=(const Phdr*)(buf.data()+eh->e_phoff);
    for(int i=0;i<eh->e_phnum;++i){ if(ph[i].p_type!=PT_LOAD) continue;
        uint64_t v=ph[i].p_vaddr, m=ph[i].p_memsz, o=ph[i].p_offset, fs=ph[i].p_filesz;
        uint64_t span = std::min<uint64_t>(m, fs);
        if(va>=v && va+need <= v+span){ off=(size_t)(o + (va-v)); return off+need <= buf.size(); }
    }
    return false;
}

template<typename Ehdr, typename Phdr>
bool patchRetAtVA(std::vector<uint8_t>& buf, uint64_t va, bool is64, uint16_t machine){
    size_t off=0; if(!vaToOff<Ehdr,Phdr>(buf,va,off,4)) return false;
    if (is64 && (machine==EM_AARCH64 || machine==0)) { // AArch64 RET
        static const uint8_t ret4[4]={0xC0,0x03,0x5F,0xD6}; std::memcpy(&buf[off],ret4,4); return true;
    }
    if (!is64 && machine==EM_ARM) { // ARM BX LR (little endian) 1E FF 2F E1
        static const uint8_t bx[4]={0x1E,0xFF,0x2F,0xE1}; std::memcpy(&buf[off],bx,4); return true;
    }
    if (!is64 && machine==EM_386) { // x86 RET C3
        buf[off]=0xC3; return true;
    }
    if (is64 && machine==EM_X86_64) { buf[off]=0xC3; return true; }
    // fallback aarch64 ret
    if (is64) { static const uint8_t ret4[4]={0xC0,0x03,0x5F,0xD6}; std::memcpy(&buf[off],ret4,4); return true; }
    return false;
}

template<typename Ehdr, typename Phdr, typename Shdr, typename Sym>
int neutralizeTokensImpl(std::vector<uint8_t>& buf, const std::vector<std::string>& tokens){
    if (buf.size()<sizeof(Ehdr)) return 0; auto* eh=(const Ehdr*)buf.data();
    if(!eh->e_shoff || (size_t)eh->e_shoff + (size_t)eh->e_shnum*sizeof(Shdr)>buf.size()) return 0;
    auto* sh=(const Shdr*)(buf.data()+eh->e_shoff);
    bool is64 = sizeof(Ehdr)==sizeof(Elf64_Ehdr);
    uint16_t machine = eh->e_machine;
    int patched=0;
    for(int pass=0;pass<2;++pass){ for(uint16_t i=0;i<eh->e_shnum;++i){
        uint32_t want = (pass==0?SHT_DYNSYM:SHT_SYMTAB);
        if(sh[i].sh_type!=want) continue; if(sh[i].sh_link>=eh->e_shnum) continue;
        const Shdr& strs=sh[sh[i].sh_link]; size_t n=sh[i].sh_entsize?(size_t)(sh[i].sh_size/sh[i].sh_entsize):0;
        if((size_t)sh[i].sh_offset + n*sizeof(Sym)>buf.size()) continue;
        auto* syms=(const Sym*)(buf.data()+sh[i].sh_offset);
        for(size_t k=0;k<n;++k){ uint32_t noff=syms[k].st_name; if(!noff || (size_t)strs.sh_offset+noff>=buf.size()) continue;
            std::string sn=(const char*)(buf.data()+strs.sh_offset+noff);
            std::string ls=lowerStr(sn);
            bool hit=false; for(auto& t:tokens){ if(ls.find(t)!=std::string::npos){ hit=true; break; } }
            if(!hit) continue;
            unsigned char stt = (unsigned char)(syms[k].st_info & 0xf);
            if(stt!=STT_FUNC && stt!=STT_GNU_IFUNC) continue;
            uint64_t va = (uint64_t)syms[k].st_value; if(!va) continue;
            if(patchRetAtVA<Ehdr,Phdr>(buf, va, is64, machine)) patched++;
        }
    }}
    return patched;
}

template<typename Ehdr, typename Phdr, typename Dyn>
int defangDtNeeded(std::vector<uint8_t>& buf){
    if (buf.size()<sizeof(Ehdr)) return 0; auto* eh=(const Ehdr*)buf.data();
    if ((size_t)eh->e_phoff + (size_t)eh->e_phnum*sizeof(Phdr)>buf.size()) return 0;
    auto* ph=(const Phdr*)(buf.data()+eh->e_phoff);
    // find dynamic
    size_t dynOff=0,dynSz=0; for(int i=0;i<eh->e_phnum;++i) if(ph[i].p_type==PT_DYNAMIC){dynOff=ph[i].p_offset; dynSz=ph[i].p_filesz; break;}
    if(!dynOff || dynOff+dynSz>buf.size()) return 0;
    size_t n=dynSz/sizeof(Dyn); auto* dyn=(Dyn*)(buf.data()+dynOff);
    uint64_t strtab=0; for(size_t i=0;i<n;++i){ if(dyn[i].d_tag==DT_STRTAB){ strtab=(uint64_t)dyn[i].d_un.d_val; break;} if(dyn[i].d_tag==DT_NULL) break; }
    if(!strtab) return 0; size_t stroff=0; if(!vaToOff<Ehdr,Phdr>(buf,strtab,stroff,1)) return 0;
    int changed=0;
    for(size_t i=0;i<n;++i){ if(dyn[i].d_tag==DT_NULL) break; if(dyn[i].d_tag!=DT_NEEDED) continue;
        size_t nameOff = stroff + (size_t)dyn[i].d_un.d_val; if(nameOff>=buf.size()) continue;
        std::string name=(const char*)(buf.data()+nameOff); std::string ln=lowerStr(name);
        if(ln.find("pairip")==std::string::npos) continue;
        // defang in-place, keep length/suffix
        for(size_t j=nameOff; j<buf.size() && buf[j]!=0; ++j){
            char c=(char)buf[j]; if(c=='i') buf[j]='1'; else if(c=='I') buf[j]='1'; else if(c=='p' && j+1<buf.size() && (buf[j+1]=='a'||buf[j+1]=='A')) { /*keep*/ }
        }
        // also force "pairipcore.so" -> "pa1r1pcore.so" style by targeted replace in that span
        std::string seg(name); std::string rep=seg; for(auto &c:rep){ if(c=='i') c='1'; if(c=='I') c='1'; }
        if(rep.size()==seg.size()) std::memcpy(&buf[nameOff], rep.data(), rep.size());
        changed++;
    }
    return changed;
}

template<typename Ehdr, typename Phdr, typename Dyn>
int patchInit(std::vector<uint8_t>& buf){
    if (buf.size()<sizeof(Ehdr)) return 0; auto* eh=(const Ehdr*)buf.data();
    if ((size_t)eh->e_phoff + (size_t)eh->e_phnum*sizeof(Phdr)>buf.size()) return 0;
    auto* ph=(const Phdr*)(buf.data()+eh->e_phoff);
    size_t dynOff=0,dynSz=0; for(int i=0;i<eh->e_phnum;++i) if(ph[i].p_type==PT_DYNAMIC){dynOff=ph[i].p_offset; dynSz=ph[i].p_filesz; break;}
    if(!dynOff || dynOff+dynSz>buf.size()) return 0;
    size_t n=dynSz/sizeof(Dyn); auto* dyn=(Dyn*)(buf.data()+dynOff);
    uint64_t initArr=0, initArrSz=0, init=0;
    for(size_t i=0;i<n;++i){ auto t=dyn[i].d_tag; auto v=(uint64_t)dyn[i].d_un.d_val;
        if(t==DT_NULL) break; if(t==DT_INIT_ARRAY) initArr=v; else if(t==DT_INIT_ARRAYSZ) initArrSz=v; else if(t==DT_INIT) init=v; }
    int changed=0;
    if(initArr && initArrSz){ size_t off=0; if(vaToOff<Ehdr,Phdr>(buf,initArr,off,1)){
        size_t end = std::min(buf.size(), off + (size_t)initArrSz); for(size_t i=off;i<end;++i) buf[i]=0; changed++; }
    }
    if(init){ // try make DT_INIT point to a RET by patching its prologue if in file
        bool is64 = sizeof(Ehdr)==sizeof(Elf64_Ehdr);
        if(patchRetAtVA<Ehdr,Phdr>(buf, init, is64, eh->e_machine)) changed++;
    }
    return changed;
}

} // namespace

int neutralizeExportFunctionsByNameToken(std::vector<uint8_t>& buf, const std::string& token) {
    if (buf.size() < EI_NIDENT || std::memcmp(buf.data(), ELFMAG, SELFMAG)!=0) return 0;
    std::vector<std::string> tokens{lowerStr(token)};
    if (buf[EI_CLASS]==ELFCLASS64) return neutralizeTokensImpl<Elf64_Ehdr,Elf64_Phdr,Elf64_Shdr,Elf64_Sym>(buf,tokens);
    if (buf[EI_CLASS]==ELFCLASS32) return neutralizeTokensImpl<Elf32_Ehdr,Elf32_Phdr,Elf32_Shdr,Elf32_Sym>(buf,tokens);
    return 0;
}

int advancedPairipPatch(std::vector<uint8_t>& buf){
    if (buf.size() < EI_NIDENT || std::memcmp(buf.data(), ELFMAG, SELFMAG)!=0) return 0;
    int changes = 0;
    const std::vector<std::pair<std::string,std::string>> reps = {
        {"libpairipcore.so","libpa1r1pcore.so"},
        {"com/pairip/","com/pa1r1p/"},
        {"com.pairip.","com.pa1r1p."},
        {"ExecuteProgram","Execut0Program"},
        {"executeVM","execut0VM"},
        {"licensecheck","licensechec0"},
        {"LicenseCheck","LicenseChec0"},
        {"/proc/self/maps","/proc/self/m0ps"},
        {"TracerPid","Trac0rPid"},
        {"frida-server","fr1da-server"},
        {"frida","fr1da"},
        {"gum-js-loop","gum-js-lo0p"},
        {"Pairip","Pa1rip"},
        {"pairip","pa1rip"},
        {"PAIRIP","PA1RIP"},
    };
    for(auto& r:reps) changes += replaceAll(buf,r.first,r.second);

    std::vector<std::string> tokens = {"pairip","execute","license","jni_onload","vm"};
    if (buf[EI_CLASS]==ELFCLASS64) {
        changes += defangDtNeeded<Elf64_Ehdr,Elf64_Phdr,Elf64_Dyn>(buf);
        changes += patchInit<Elf64_Ehdr,Elf64_Phdr,Elf64_Dyn>(buf);
        changes += neutralizeTokensImpl<Elf64_Ehdr,Elf64_Phdr,Elf64_Shdr,Elf64_Sym>(buf,tokens);
    } else if (buf[EI_CLASS]==ELFCLASS32) {
        changes += defangDtNeeded<Elf32_Ehdr,Elf32_Phdr,Elf32_Dyn>(buf);
        changes += patchInit<Elf32_Ehdr,Elf32_Phdr,Elf32_Dyn>(buf);
        changes += neutralizeTokensImpl<Elf32_Ehdr,Elf32_Phdr,Elf32_Shdr,Elf32_Sym>(buf,tokens);
    }
    return changes;
}

