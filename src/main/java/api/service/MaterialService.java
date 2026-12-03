package api.service;

import api.dto.MaterialRequestDTO;
import api.dto.MaterialResponseDTO;
import api.mapper.MaterialMapper;
import api.repository.MaterialRepository;
import api.repository.TipoMaterialRepository;
import org.springframework.stereotype.Service;

import java.util.List;

// CAMADA: Service
// RESPONSABILIDADE: cadastrar e consultar materiais.
// REGRAS:
//         R3: Não podem exitir materiais duplicados (com mesmo nome e unidade de medida)
// ROTAS ATENDIDAS: GET /materiais, GET /materiais/{id}, POST /materiais e DELETE /materiais/{id}
// SITUAÇÃO: implementada.
@Service
public class MaterialService {

    private final MaterialRepository materialRepository;
    private final MaterialMapper materialMapper;
    private final TipoMaterialRepository tipoMaterialRepository;

    public MaterialService(MaterialRepository materialRepository, MaterialMapper materialMapper, TipoMaterialRepository tipoMaterialRepository) {
        this.materialRepository = materialRepository;
        this.materialMapper = materialMapper;
        this.tipoMaterialRepository = tipoMaterialRepository;
    }

    public List<MaterialResponseDTO> listar() {
        return materialMapper.toResponseList(this.materialRepository.findAll());
    }

    public MaterialResponseDTO listarPorId(Long id) {
        var material = this.materialRepository.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Material não encontrado!"));

        return this.materialMapper.toResponse(material);
    }

    public MaterialResponseDTO criar(MaterialRequestDTO requestDTO) {
        var tipoMaterial = this.tipoMaterialRepository.findById(requestDTO.tipoMaterialId()).orElseThrow(() -> new RecursoNaoEncontradoException("Tipo Material não encontrado!"));

        if (this.materialRepository.existsByNomeIgnoreCaseAndUnidadeMedida(requestDTO.nome().trim(), requestDTO.unidadeMedida())) {
            throw new RegraDeNegocioException("Já existe um material com esse nome e unidade de medida!");
        }

        var material = this.materialRepository.save(materialMapper.toEntity(requestDTO, tipoMaterial));

        return this.materialMapper.toResponse(material);
    }

    public MaterialResponseDTO atualizar(Long id, MaterialRequestDTO requestDTO) {
        var material = materialRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Material não encontrado!"));

        var tipoMaterial = tipoMaterialRepository.findById(requestDTO.tipoMaterialId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Tipo Material não encontrado!"));

        String nome = requestDTO.nome().trim();

        boolean duplicado = materialRepository
                .existsByNomeIgnoreCaseAndUnidadeMedida(nome, requestDTO.unidadeMedida())
                && (!material.getNome().equalsIgnoreCase(nome)
                    || material.getUnidadeMedida() != requestDTO.unidadeMedida());

        if (duplicado) {
            throw new RegraDeNegocioException("Já existe um material com esse nome e unidade de medida!");
        }

        material.setNome(nome);
        material.setUnidadeMedida(requestDTO.unidadeMedida());
        material.setPrecoPorUnidade(requestDTO.precoPorUnidade());
        material.setTipoMaterial(tipoMaterial);

        return materialMapper.toResponse(materialRepository.save(material));
    }

    public void remover(Long id) {
        var material = this.materialRepository.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Material não encontrado!"));

        this.materialRepository.delete(material);
    }
}
