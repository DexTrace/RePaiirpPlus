#include "elf_patcher.h"
#include <elf.h>
#include <cstring>
#include <algorithm>

ElfPatcher::ElfPatcher(std::vector<uint8_t> data) : data_(std::move(data)) {}

bool ElfPatcher::valid() const {
    return data_.size() >= EI_NIDENT && std::memcmp(data_.data(), ELFMAG, SELFMAG) == 0;
}

PatchResult ElfPatcher::replaceAsciiString(const std::string& from, const std::string& to) {
    if (from.empty() || from.size() != to.size()) return {false, 0, "from/to must be same non-empty length"};
    return replacePattern(std::vector<uint8_t>(from.begin(), from.end()),
                          std::vector<uint8_t>(to.begin(), to.end()));
}

PatchResult ElfPatcher::replacePattern(const std::vector<uint8_t>& from, const std::vector<uint8_t>& to) {
    if (from.empty() || from.size() != to.size()) return {false, 0, "pattern size mismatch"};
    int changes = 0;
    for (size_t i = 0; i + from.size() <= data_.size(); ++i) {
        if (std::memcmp(&data_[i], from.data(), from.size()) == 0) {
            std::memcpy(&data_[i], to.data(), to.size());
            changes++;
        }
    }
    return {true, changes, changes ? "patched" : "no matches"};
}

template <typename Ehdr, typename Shdr, typename Sym>
static std::vector<std::string> symsImpl(const std::vector<uint8_t>& buf, const std::string& token) {
    std::vector<std::string> out;
    if (buf.size() < sizeof(Ehdr)) return out;
    auto* eh = reinterpret_cast<const Ehdr*>(buf.data());
    if (!eh->e_shoff || (size_t)eh->e_shoff + (size_t)eh->e_shnum * sizeof(Shdr) > buf.size()) return out;
    auto* sh = reinterpret_cast<const Shdr*>(buf.data() + eh->e_shoff);
    auto lower = [](std::string s){ for(char& c:s) c=(char)tolower((unsigned char)c); return s; };
    std::string needle = lower(token);
    for (int pass=0; pass<2; ++pass) {
        for (uint16_t i=0;i<eh->e_shnum;++i) {
            if (sh[i].sh_type != (pass==0?SHT_SYMTAB:SHT_DYNSYM)) continue;
            if (sh[i].sh_link >= eh->e_shnum) continue;
            const Shdr& strs = sh[sh[i].sh_link];
            size_t n = sh[i].sh_entsize ? (size_t)(sh[i].sh_size/sh[i].sh_entsize) : 0;
            if ((size_t)sh[i].sh_offset + n*sizeof(Sym) > buf.size()) continue;
            auto* syms = reinterpret_cast<const Sym*>(buf.data()+sh[i].sh_offset);
            for (size_t k=0;k<n;++k) {
                uint32_t noff = syms[k].st_name;
                if (!noff || (size_t)strs.sh_offset+noff >= buf.size()) continue;
                std::string sn = reinterpret_cast<const char*>(buf.data()+strs.sh_offset+noff);
                if (lower(sn).find(needle) != std::string::npos) out.push_back(sn);
            }
        }
    }
    std::sort(out.begin(), out.end()); out.erase(std::unique(out.begin(), out.end()), out.end());
    return out;
}

std::vector<std::string> ElfPatcher::findSymbolsContaining(const std::string& token) const {
    if (!valid()) return {};
    if (data_[EI_CLASS] == ELFCLASS64) return symsImpl<Elf64_Ehdr,Elf64_Shdr,Elf64_Sym>(data_, token);
    if (data_[EI_CLASS] == ELFCLASS32) return symsImpl<Elf32_Ehdr,Elf32_Shdr,Elf32_Sym>(data_, token);
    return {};
}
